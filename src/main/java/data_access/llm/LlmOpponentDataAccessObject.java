package data_access.llm;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.nio.CharBuffer;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import entity.Action;
import entity.ActionType;
import entity.BotProfile;
import entity.DecisionContext;
import use_case.opponent_action.OpponentActionDecisionDataAccessInterface;
import use_case.opponent_action.OpponentUnavailableException;

/**
 * Asks one LLM provider for the computer opponent's next action.
 *
 * <p>A key entered for this session takes precedence over a key remembered
 * in the system credential store, followed by the startup key.
 * {@link LlmSettings} reads the selected provider's startup key from the
 * environment or {@code data/llm.properties}. Without a key this object
 * {@linkplain #isConfigured() is not configured} and never uses the network.
 * The key is sent to the service and nowhere else: it is not logged, not
 * written to a file, and not part of any exception.
 *
 * <p>The model is told how to play by the {@link BotProfile} and what the
 * turn looks like by the {@link DecisionContext}. Nothing else about the game
 * is sent, so the model cannot see the human's cards.
 *
 * <p>Every way in which a decision can fail to arrive ends in an
 * {@link OpponentUnavailableException}: no key, no connection, no reply in
 * time, an error from the service, a refusal, or an answer that cannot be
 * read or names an action that is not legal. The use case then lets the
 * built-in strategy decide. A request is tried once, because a second try
 * would keep the person at the table waiting.
 *
 * <p>A service that did not answer in time is left alone for a minute. Until
 * the minute is over, {@link #decide} fails at once without using the
 * network, so that the person at the table does not wait the whole time
 * again on every turn of the opponent. After the minute the service is tried
 * again, and another request that gets no answer in time starts another
 * minute.
 */
public class LlmOpponentDataAccessObject implements OpponentActionDecisionDataAccessInterface {
    private static final Path DEFAULT_SETTINGS_FILE = Paths.get("data",
            "llm.properties");

    /**
     * How long the service is left alone after a request that timed out.
     * The message below calls it a minute.
     */
    private static final long PAUSE_SECONDS = 60;
    private static final long PAUSE_NANOS = TimeUnit.SECONDS.toNanos(PAUSE_SECONDS);
    private static final String PAUSED = "The LLM service did not answer in time and is left "
            + "alone for a minute.";

    private static final DecisionContext TEST_TURN = new DecisionContext(List.of(), List.of(),
            0, 0, List.of(ActionType.CHECK), 0, 0, 0);

    private final LlmSettings settings;
    private final LlmApi api;
    private final LlmTransport transport;
    private final LongSupplier nanoClock;
    private final SavedApiKeyStore savedKeys;
    private char[] sessionApiKey;
    private String sessionKeyName = "";
    // Under savedKeyLock, null means that no lookup has been attempted yet.
    private final Object savedKeyLock = new Object();
    private char[] rememberedKey;

    /** Whether a request has ever timed out. Until then {@link #pausedUntil} means nothing. */
    private volatile boolean timedOut;

    /** The reading of the nanosecond clock at which the pause after the latest timeout ends. */
    private volatile long pausedUntil;

    /**
     * Creates the object with the settings found in the environment and in
     * the file {@code data/llm.properties}, which does not have to exist.
     */
    public LlmOpponentDataAccessObject() {
        this(DEFAULT_SETTINGS_FILE);
    }

    /**
     * Creates the object with the settings found in the environment and in
     * the given properties file.
     *
     * @param settingsFile the properties file; it does not have to exist
     */
    public LlmOpponentDataAccessObject(Path settingsFile) {
        this(LlmProviders.anthropic(), settingsFile);
    }

    /** Creates an opponent with the given provider's settings, credentials and wire protocol. */
    public LlmOpponentDataAccessObject(LlmProvider provider, Path settingsFile) {
        this(LlmSettings.load(provider, System.getenv(), settingsFile));
    }

    private LlmOpponentDataAccessObject(LlmSettings settings) {
        this(settings, new LlmHttpTransport(settings.getTimeout()), System::nanoTime,
                new SystemApiKeyStore(settings.getProvider()));
    }

    /**
     * Creates the object with settings and a transport that are already
     * made. Tests use this to put a scripted transport in place of the
     * network.
     *
     * @param settings how to reach the service
     * @param transport what sends the requests
     * @throws IllegalArgumentException if an argument is null
     */
    LlmOpponentDataAccessObject(LlmSettings settings, LlmTransport transport) {
        this(settings, transport, System::nanoTime);
    }

    /**
     * Creates the object with settings, a transport, and a clock that are
     * already made. Tests use this to let a minute pass without waiting for
     * it.
     *
     * @param settings how to reach the service
     * @param transport what sends the requests
     * @param nanoClock gives the time in nanoseconds, counted from any fixed
     *        moment, the way {@link System#nanoTime()} does
     * @throws IllegalArgumentException if an argument is null
     */
    LlmOpponentDataAccessObject(LlmSettings settings, LlmTransport transport,
                                LongSupplier nanoClock) {
        this(settings, transport, nanoClock, null);
    }

    LlmOpponentDataAccessObject(LlmSettings settings, LlmTransport transport,
                                LongSupplier nanoClock, SavedApiKeyStore savedKeys) {
        if (settings == null || transport == null || nanoClock == null) {
            throw new IllegalArgumentException("settings, transport, and clock must not be null");
        }
        this.settings = settings;
        this.api = settings.getProvider();
        this.transport = transport;
        this.nanoClock = nanoClock;
        this.savedKeys = savedKeys;
    }

    /** Returns the provider this opponent sends its decisions to. */
    public LlmProvider provider() {
        return settings.getProvider();
    }

    /**
     * Returns whether an API key was found. If not, {@link #decide} fails at
     * once, without using the network.
     *
     * @return true if the LLM service can be asked
     */
    @Override
    public boolean isConfigured() {
        synchronized (this) {
            if (this.sessionApiKey != null || this.settings.isConfigured()) {
                return true;
            }
        }
        synchronized (savedKeyLock) {
            return rememberedKey().length != 0;
        }
    }

    /**
     * Copies a valid key for this session. The caller owns the input array and
     * can erase it after the call.
     *
     * @return whether the input was accepted; an invalid entry preserves the previous key
     */
    public synchronized boolean setSessionApiKey(char[] candidate) {
        if (candidate == null) {
            return false;
        }
        CharBuffer key = LlmSettings.usableKey(CharBuffer.wrap(candidate));
        if (!key.hasRemaining()) {
            return false;
        }
        char[] replacement = new char[key.remaining()];
        key.get(replacement);
        clearSessionApiKey();
        this.sessionApiKey = replacement;
        return true;
    }

    /**
     * Erases the session override. Subsequent requests can use the remembered or startup key.
     */
    public synchronized void clearSessionApiKey() {
        sessionKeyName = "";
        if (this.sessionApiKey != null) {
            Arrays.fill(this.sessionApiKey, '\0');
            this.sessionApiKey = null;
        }
    }

    /**
     * Stores a validated key for future launches. The caller retains ownership of the input array.
     */
    public void rememberApiKey(char[] candidate) {
        rememberApiKey(null, candidate);
    }

    void rememberApiKey(String name, char[] candidate) {
        if (candidate == null) {
            throw new IllegalArgumentException("Enter a valid API key.");
        }
        CharBuffer value = LlmSettings.usableKey(CharBuffer.wrap(candidate));
        if (!value.hasRemaining()) {
            throw new IllegalArgumentException("Enter a valid API key.");
        }
        char[] key = new char[value.remaining()];
        value.get(key);
        try {
            synchronized (savedKeyLock) {
                if (name == null) {
                    credentialStore().save(key);
                } else {
                    credentialStore().save(name, key);
                }
                replaceRememberedKey(key.clone());
                synchronized (this) {
                    if (name != null && Arrays.equals(key, sessionApiKey)) {
                        sessionKeyName = name.strip();
                    }
                }
            }
        } finally {
            Arrays.fill(key, '\0');
        }
    }

    /**
     * Removes the durable copy. An explicitly entered session key continues to work.
     */
    public void forgetApiKey() {
        forgetApiKey(null);
    }

    void forgetApiKey(String name) {
        synchronized (savedKeyLock) {
            if (name == null) {
                credentialStore().delete();
            } else {
                credentialStore().delete(name);
            }
            replaceRememberedKey(null);
            synchronized (this) {
                if (name == null || sessionKeyName.equals(name)) {
                    sessionKeyName = "";
                }
            }
        }
    }

    List<String> savedKeyNames() {
        return savedKeys == null ? List.of() : savedKeys.names();
    }

    String selectedKeyName() {
        synchronized (this) {
            if (sessionApiKey != null) {
                return sessionKeyName;
            }
        }
        return savedKeys == null ? "" : savedKeys.selectedName();
    }

    void selectSavedKey(String name) {
        synchronized (savedKeyLock) {
            SavedApiKeyStore store = credentialStore();
            char[] key = store.load(name);
            try {
                if (key.length == 0) {
                    throw new IllegalStateException("The saved key is unavailable.");
                }
                store.select(name);
                replaceRememberedKey(key.clone());
                clearSessionApiKey();
            } finally {
                Arrays.fill(key, '\0');
            }
        }
    }

    private SavedApiKeyStore credentialStore() {
        if (savedKeys == null) {
            throw new IllegalStateException("System credential storage is unavailable.");
        }
        return savedKeys;
    }

    private char[] rememberedKey() {
        if (rememberedKey == null) {
            try {
                rememberedKey = savedKeys == null ? new char[0] : savedKeys.load();
            } catch (IllegalStateException unavailable) {
                // A locked or unavailable credential store does not prevent offline play.
                rememberedKey = new char[0];
            }
        }
        return rememberedKey;
    }

    private void replaceRememberedKey(char[] replacement) {
        if (rememberedKey != null) {
            Arrays.fill(rememberedKey, '\0');
        }
        rememberedKey = replacement;
    }

    private String keyForRequest() {
        synchronized (this) {
            if (sessionApiKey != null) {
                return new String(sessionApiKey);
            }
        }
        synchronized (savedKeyLock) {
            char[] saved = rememberedKey();
            synchronized (this) {
                // The user can paste a session key while the system store is unlocking.
                if (sessionApiKey != null) {
                    return new String(sessionApiKey);
                }
            }
            return saved.length == 0 ? settings.getApiKey() : new String(saved);
        }
    }

    /**
     * Asks the model for the computer opponent's next action. In the minute
     * after a request that got no answer in time, nothing is sent and the
     * call fails at once.
     *
     * @param context what the computer player can see, and nothing else
     * @param profile the playing style the opponent should follow
     * @return an action whose type is legal for the context; the amount of a
     *         bet or a raise is within the legal range
     * @throws OpponentUnavailableException if no decision could be obtained;
     *         the message says why in a few words
     * @throws IllegalArgumentException if context or profile is null
     */
    @Override
    public Action decide(DecisionContext context, BotProfile profile)
            throws OpponentUnavailableException {
        if (context == null || profile == null) {
            throw new IllegalArgumentException("context and profile must not be null");
        }
        String apiKey = requireKey();
        if (isPaused()) {
            throw new OpponentUnavailableException(PAUSED);
        }
        if (context.getLegalActionTypes().isEmpty()) {
            throw new OpponentUnavailableException("There is no legal action to choose from.");
        }
        return requestDecision(apiKey, context, LlmPrompt.systemPrompt(profile), LlmPrompt.userMessage(context));
    }

    /** An explicit probe uses the active model and credential, even during a gameplay cooldown. */
    void testApi() throws OpponentUnavailableException {
        requestDecision(keyForTest(), TEST_TURN, "This is a poker API connection test.",
                "Reply with action CHECK, amount 0, and reason OK.");
        timedOut = false;
    }

    /** A named key must pass on its own, even when a usable startup key is also available. */
    private String keyForTest() throws OpponentUnavailableException {
        synchronized (this) {
            if (sessionApiKey != null) {
                return new String(sessionApiKey);
            }
        }
        synchronized (savedKeyLock) {
            String name = savedKeys == null ? "" : savedKeys.selectedName();
            if (!name.isEmpty()) {
                char[] key = savedKeys.load(name);
                try {
                    if (key.length == 0) {
                        throw new OpponentUnavailableException("No API key is available for this profile.");
                    }
                    return new String(key);
                } finally {
                    Arrays.fill(key, '\0');
                }
            }
            return requireKey();
        }
    }

    private String requireKey() throws OpponentUnavailableException {
        String apiKey = keyForRequest();
        if (apiKey.isEmpty()) {
            throw new OpponentUnavailableException("No API key is set for the LLM opponent.");
        }
        return apiKey;
    }

    private Action requestDecision(String apiKey, DecisionContext context, String systemPrompt,
                                   String userMessage) throws OpponentUnavailableException {
        try {
            String body = api.requestBody(settings.getModel(), systemPrompt, userMessage, context.getLegalActionTypes());
            String answer = api.answerText(send(body, apiKey));
            return LlmDecisionParser.parse(answer, context);
        } catch (RuntimeException exception) {
            throw unavailable("The LLM opponent failed", exception);
        }
    }

    private LlmHttpReply send(String body, String apiKey) throws OpponentUnavailableException {
        LlmHttpReply reply;
        try {
            reply = this.transport.post(api.endpoint(settings.getBaseUrl(), settings.getModel()),
                    api.headers(apiKey), body);
        } catch (HttpTimeoutException exception) {
            // A connection that could not be made in time ends here too.
            // Either way the next turns do not wait.
            startPause();
            long seconds = this.settings.getTimeout().getSeconds();
            throw new OpponentUnavailableException("The LLM service did not answer within "
                    + seconds + " s.");
        } catch (IOException exception) {
            throw unavailable("The LLM service could not be reached", exception);
        }
        if (reply == null) {
            throw new OpponentUnavailableException("The LLM service gave no reply.");
        }
        return reply;
    }

    /**
     * Returns whether the service is being left alone after a request that
     * timed out. The two times are compared by their difference, because a
     * nanosecond clock may start anywhere, below zero too.
     */
    private boolean isPaused() {
        return this.timedOut && this.nanoClock.getAsLong() - this.pausedUntil < 0;
    }

    /**
     * Leaves the service alone from now on for the length of the pause.
     */
    private void startPause() {
        this.pausedUntil = this.nanoClock.getAsLong() + PAUSE_NANOS;
        this.timedOut = true;
    }

    /**
     * Builds the exception for a failure of some other kind. Only the kind of
     * failure is named. Its own message is left out and it is not attached as
     * the cause, because that text comes from elsewhere and the API key must
     * never be readable from an exception.
     *
     * @param reason what went wrong, without a full stop
     * @param failure the failure underneath
     * @return the exception to throw
     */
    private static OpponentUnavailableException unavailable(String reason, Exception failure) {
        String kind = failure.getClass().getSimpleName();
        if (kind.isEmpty()) {
            kind = failure.getClass().getName();
        }
        return new OpponentUnavailableException(reason + " (" + kind + ").");
    }
}
