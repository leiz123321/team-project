package data_access.llm;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import entity.Action;
import entity.BotProfile;
import entity.DecisionContext;
import use_case.configure_bot.ProviderSettingsDataAccessInterface;
import use_case.opponent_action.OpponentActionDecisionDataAccessInterface;
import use_case.opponent_action.OpponentUnavailableException;

/** Routes opponent decisions and credential operations to the appropriate LLM provider. */
public final class LlmOpponentProviders implements ProviderSettingsDataAccessInterface,
        OpponentActionDecisionDataAccessInterface {
    private final Map<String, LlmOpponentDataAccessObject> opponents = new LinkedHashMap<>();
    private final FileProviderSelectionStore preference;
    private volatile LlmOpponentDataAccessObject selected;

    public LlmOpponentProviders(Path directory) {
        this(LlmProviders.supported(), directory);
    }

    public LlmOpponentProviders(List<? extends LlmProvider> providers, Path directory) {
        this(directory.resolve("llm-provider"), providers.stream()
                .map(provider -> new LlmOpponentDataAccessObject(
                        provider, directory.resolve("llm.properties")))
                .collect(Collectors.toList()));
    }

    /** A null selection file leaves the provider choice local to this application session. */
    public LlmOpponentProviders(Path selectionFile, List<LlmOpponentDataAccessObject> available) {
        if (available.isEmpty()) {
            throw new IllegalArgumentException("At least one LLM provider is required.");
        }
        preference = new FileProviderSelectionStore(selectionFile);
        for (LlmOpponentDataAccessObject opponent : available) {
            opponents.put(opponent.provider().displayName(), opponent);
        }
        String savedId = preference.read();
        selected = available.stream().filter(opponent -> opponent.provider().id().equals(savedId))
                .findFirst().orElse(available.get(0));
    }

    @Override
    public List<String> providerNames() {
        return List.copyOf(opponents.keySet());
    }

    @Override
    public String selectedProvider() {
        return selected.provider().displayName();
    }

    @Override
    public void selectProvider(String name) {
        selected = find(name);
    }

    @Override
    public void saveSelectedProvider(String name) {
        preference.save(find(name).provider().id());
    }

    @Override
    public boolean setSessionApiKey(String name, char[] key) {
        return find(name).setSessionApiKey(key);
    }

    @Override
    public void clearSessionApiKey(String name) {
        find(name).clearSessionApiKey();
    }

    @Override
    public void rememberApiKey(String name, char[] key) {
        find(name).rememberApiKey(key);
    }

    @Override
    public void forgetApiKey(String name) {
        find(name).forgetApiKey();
    }

    @Override
    public boolean isConfigured() {
        return selected.isConfigured();
    }

    @Override
    public List<String> savedKeyNames(String provider) {
        return find(provider).savedKeyNames();
    }

    @Override
    public String selectedKeyName(String provider) {
        return find(provider).selectedKeyName();
    }

    @Override
    public void rememberApiKey(String provider, String keyName, char[] key) {
        find(provider).rememberApiKey(keyName, key);
    }

    @Override
    public void selectSavedKey(String provider, String keyName) {
        find(provider).selectSavedKey(keyName);
    }

    @Override
    public void forgetApiKey(String provider, String keyName) {
        find(provider).forgetApiKey(keyName);
    }

    @Override
    public void testApi(String provider) throws OpponentUnavailableException {
        find(provider).testApi();
    }

    private LlmOpponentDataAccessObject find(String name) {
        LlmOpponentDataAccessObject opponent = opponents.get(name);
        if (opponent == null) {
            throw new IllegalArgumentException("Unknown LLM provider.");
        }
        return opponent;
    }

    @Override
    public Action decide(DecisionContext context, BotProfile profile)
            throws OpponentUnavailableException {
        return selected.decide(context, profile);
    }
}
