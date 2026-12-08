package data_access.llm;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import app.AppBuilder;
import data_access.llm.LlmOpponentDataAccessObjectTest.ScriptedTransport;
import view.ViewManager;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionKeyIntegrationTest {
    private static final String TEST_KEY = "offline-session-fixture";

    private final MemoryVault vault = new MemoryVault();

    private SystemApiKeyStore keys() {
        return new SystemApiKeyStore(LlmProviders.anthropic(), data.resolve("api-key.saved"), vault);
    }

    @TempDir
    Path data;

    @Test
    void keyEnteredDuringAHandReachesTheRequestAndStaysInThatSession() throws Exception {
        ScriptedTransport transport = ScriptedTransport.answering("{\"action\":\"FOLD\",\"amount\":0}");
        LlmOpponentDataAccessObject opponent = newOpponent(transport);
        ViewManager app = onEdt(() -> {
            ViewManager application = AppBuilder.createApplication(data, opponent);
            click(application, "Play");
            click(application, "New Hand");
            return application;
        });
        awaitEnabled(app, "Call 5");
        onEdt(() -> {
            click(app, "Back to Menu");
            click(app, "Opponent Settings");
            return null;
        });
        awaitEnabled(app, "Use for this session");
        onEdt(() -> {
            JPasswordField field = passwordField(app);
            assertTrue(field.echoCharIsSet());
            assertFalse(opponent.isConfigured());
            assertFalse(rememberBox(app).isSelected());
            field.setText(TEST_KEY);
            click(app, "Use for this session");
            assertEquals(0, field.getPassword().length);
            return null;
        });
        awaitStatus(app, "Session key set.");
        onEdt(() -> {
            assertTrue(opponent.isConfigured());
            click(app, "Save");
            click(app, "Back to Menu");
            click(app, "Play");
            click(app, "Call 5");
            return null;
        });
        awaitEnabled(app, "New Hand");
        assertEquals(1, transport.calls());
        assertEquals(TEST_KEY, transport.lastHeaders().get("x-api-key"));
        assertFalse(transport.lastBody().contains(TEST_KEY));

        assertTrue(Files.isRegularFile(data.resolve("bot_profile.json")));
        assertTrue(Files.isRegularFile(data.resolve("hand_history.json")));
        try (Stream<Path> paths = Files.walk(data)) {
            List<Path> files = paths.filter(Files::isRegularFile).collect(Collectors.toList());
            for (Path file : files) {
                assertFalse(Files.readString(file).contains(TEST_KEY), file.getFileName().toString());
            }
        }

        onEdt(() -> {
            // Start again before clearing the first session, using the same files and an empty environment.
            LlmOpponentDataAccessObject freshOpponent = newOpponent(transport);
            ViewManager restarted = AppBuilder.createApplication(data, freshOpponent);
            click(restarted, "Opponent Settings");
            assertEquals(0, passwordField(restarted).getPassword().length);
            assertFalse(freshOpponent.isConfigured());
            assertTrue(opponent.isConfigured());

            click(app, "Back to Menu");
            click(app, "Opponent Settings");
            assertEquals(0, passwordField(app).getPassword().length);
            return null;
        });
        awaitEnabled(app, "Clear session key");
        onEdt(() -> {
            click(app, "Clear session key");
            return null;
        });
        awaitStatus(app, "Session key cleared.");
        assertFalse(opponent.isConfigured());
        assertEquals(1, transport.calls());
    }

    @Test
    void rememberedKeyWorksAfterRestartUntilForgotten() throws Exception {
        ScriptedTransport transport = ScriptedTransport.answering("{\"action\":\"FOLD\",\"amount\":0}");
        ViewManager first = submitRememberedKey(transport);
        awaitStatus(first, "Key saved on this device.");
        assertArrayEquals(TEST_KEY.toCharArray(), keys().load());

        ViewManager restarted = onEdt(() -> AppBuilder.createApplication(data, newOpponent(transport)));
        playFirstHand(restarted);
        assertEquals(1, transport.calls());
        assertEquals(TEST_KEY, transport.lastHeaders().get("x-api-key"));

        onEdt(() -> {
            click(restarted, "Back to Menu");
            click(restarted, "Opponent Settings");
            assertEquals(0, passwordField(restarted).getPassword().length);
            return null;
        });
        awaitEnabled(restarted, "Forget saved key");
        onEdt(() -> {
            click(restarted, "Forget saved key");
            return null;
        });
        awaitStatus(restarted, "Saved key removed. Any key entered for this session stays active.");
        assertEquals(0, keys().load().length);
        assertFalse(newOpponent(transport).isConfigured());

        String startupKey = "offline-startup-fixture";
        LlmSettings settings = LlmSettings.load(Map.of(LlmSettings.API_KEY_VARIABLE, startupKey),
                data.resolve("llm.properties"));
        ViewManager afterForget = onEdt(() -> AppBuilder.createApplication(data,
                new LlmOpponentDataAccessObject(settings, transport, System::nanoTime, keys())));
        playFirstHand(afterForget);
        assertEquals(2, transport.calls());
        assertEquals(startupKey, transport.lastHeaders().get("x-api-key"));
    }

    @Test
    void failedRememberReportsTheFailureAndTheKeyStillWorksForThisSession() throws Exception {
        vault.refuseSave = true;
        ScriptedTransport transport = ScriptedTransport.answering("{\"action\":\"FOLD\",\"amount\":0}");
        ViewManager app = submitRememberedKey(transport);
        awaitStatus(app, "Session key set. Could not save it on this device.");
        onEdt(() -> {
            assertEquals(0, passwordField(app).getPassword().length);
            click(app, "Back to Menu");
            return null;
        });
        playFirstHand(app);
        assertEquals(1, transport.calls());
        assertEquals(TEST_KEY, transport.lastHeaders().get("x-api-key"));
        assertFalse(newOpponent(transport).isConfigured());
    }

    @Test
    void switchingNamedKeysAfterRestartChangesTheCredentialUsedByTestApi() throws Exception {
        String secondKey = "offline-second-account-fixture";
        ScriptedTransport transport = ScriptedTransport.answering("{\"action\":\"CHECK\",\"amount\":0}");
        ViewManager app = submitRememberedKey(transport);
        awaitStatus(app, "Key saved on this device.");
        submitNamedKey(app, "Second", secondKey);
        awaitStatus(app, "Key saved on this device.");

        ViewManager restarted = openSettings(transport);
        onEdt(() -> {
            JComboBox<?> saved = labeled(restarted, "Saved key", JComboBox.class);
            assertEquals(2, saved.getItemCount());
            assertEquals("Second", saved.getSelectedItem());
            assertEquals(0, passwordField(restarted).getPassword().length);
            return null;
        });
        assertEquals(0, transport.calls());
        for (String name : List.of("First", "Second")) {
            onEdt(() -> {
                labeled(restarted, "Saved key", JComboBox.class).setSelectedItem(name);
                return null;
            });
            awaitStatus(restarted, "Saved key selected.");
            awaitEnabled(restarted, "Test API");
            onEdt(() -> {
                click(restarted, "Test API");
                return null;
            });
            awaitStatus(restarted, "API test succeeded.");
            awaitEnabled(restarted, "Test API");
            assertEquals(name.equals("First") ? TEST_KEY : secondKey, transport.lastHeaders().get("x-api-key"));
            assertFalse(transport.lastBody().contains(TEST_KEY));
            assertFalse(transport.lastBody().contains(secondKey));
            onEdt(() -> {
                assertTrue(visible(restarted).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                        .map(JLabel::getText).noneMatch(text -> text.contains(TEST_KEY) || text.contains(secondKey)));
                assertEquals(0, passwordField(restarted).getPassword().length);
                return null;
            });
        }
        assertEquals(2, transport.calls());
        try (Stream<Path> paths = Files.walk(data)) {
            for (Path file : paths.filter(Files::isRegularFile).collect(Collectors.toList())) {
                String contents = Files.readString(file);
                assertFalse(contents.contains(TEST_KEY) || contents.contains(secondKey));
            }
        }
    }

    private ViewManager openSettings(LlmTransport transport) throws Exception {
        ViewManager app = onEdt(() -> {
            ViewManager created = AppBuilder.createApplication(data, newOpponent(transport));
            click(created, "Opponent Settings");
            return created;
        });
        awaitEnabled(app, "Use for this session");
        return app;
    }

    private ViewManager submitRememberedKey(LlmTransport transport) throws Exception {
        ViewManager app = openSettings(transport);
        onEdt(() -> {
            assertFalse(rememberBox(app).isSelected());
            return null;
        });
        submitNamedKey(app, "First", TEST_KEY);
        return app;
    }

    private static void submitNamedKey(ViewManager app, String name, String key) throws Exception {
        awaitEnabled(app, "Test API");
        onEdt(() -> {
            JCheckBox remember = rememberBox(app);
            if (!remember.isSelected()) {
                remember.doClick(0);
            }
            labeled(app, "Key name", JTextField.class).setText(name);
            passwordField(app).setText(key);
            click(app, "Save and use key");
            return null;
        });
    }

    private static <T extends Component> T labeled(ViewManager app, String text, Class<T> type) {
        return visible(app).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .filter(label -> text.equals(label.getText())).map(JLabel::getLabelFor).filter(type::isInstance)
                .map(type::cast).findFirst().orElseThrow();
    }

    private static void playFirstHand(ViewManager app) throws Exception {
        onEdt(() -> {
            click(app, "Play");
            click(app, "New Hand");
            return null;
        });
        awaitEnabled(app, "Call 5");
        onEdt(() -> {
            click(app, "Call 5");
            return null;
        });
        awaitEnabled(app, "New Hand");
    }

    private LlmOpponentDataAccessObject newOpponent(LlmTransport transport) {
        LlmSettings settings = LlmSettings.load(Map.of(), data.resolve("llm.properties"));
        return new LlmOpponentDataAccessObject(settings, transport, System::nanoTime, keys());
    }

    private static JPasswordField passwordField(ViewManager app) {
        return visible(app).filter(JPasswordField.class::isInstance).map(JPasswordField.class::cast)
                .findFirst().orElseThrow();
    }

    private static JCheckBox rememberBox(ViewManager app) {
        return visible(app).filter(JCheckBox.class::isInstance).map(JCheckBox.class::cast)
                .filter(box -> "Remember on this device".equals(box.getText())).findFirst().orElseThrow();
    }

    private static void click(ViewManager app, String caption) {
        JButton button = buttons(app, caption).findFirst()
                .orElseThrow(() -> new AssertionError("Missing visible button: " + caption));
        assertTrue(button.isEnabled(), caption);
        button.doClick(0);
    }

    private static void awaitEnabled(ViewManager app, String caption) throws Exception {
        awaitOnEdt(() -> buttons(app, caption).anyMatch(JButton::isEnabled), caption);
    }

    private static void awaitStatus(ViewManager app, String message) throws Exception {
        awaitOnEdt(() -> visible(app).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .anyMatch(label -> message.equals(label.getText())), message);
    }

    private static void awaitOnEdt(BooleanSupplier condition, String description) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!onEdt(condition::getAsBoolean)) {
            assertTrue(System.nanoTime() < deadline, "Waiting for " + description);
            Thread.sleep(20);
        }
    }

    private static Stream<JButton> buttons(ViewManager app, String caption) {
        return visible(app).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> caption.equals(button.getText()));
    }

    private static Stream<Component> visible(Component root) {
        if (!root.isVisible()) {
            return Stream.empty();
        }
        if (root instanceof Container) {
            return Stream.concat(Stream.of(root), Arrays.stream(((Container) root).getComponents())
                    .flatMap(SessionKeyIntegrationTest::visible));
        }
        return Stream.of(root);
    }

    private static <T> T onEdt(Callable<T> operation) throws Exception {
        FutureTask<T> result = new FutureTask<>(operation);
        SwingUtilities.invokeAndWait(result);
        return result.get();
    }

    /** Shares only the simulated operating-system keyring across application instances. */
    private static final class MemoryVault implements SystemApiKeyStore.Vault {
        private final Map<String, char[]> keys = new HashMap<>();
        private boolean refuseSave;

        @Override
        public synchronized char[] read(String account) {
            return keys.getOrDefault(account, new char[0]).clone();
        }

        @Override
        public synchronized void write(String account, char[] key) {
            if (refuseSave) {
                throw new IllegalStateException("Test credential store is locked");
            }
            keys.put(account, key.clone());
        }

        @Override
        public synchronized void remove(String account) {
            keys.remove(account);
        }
    }
}
