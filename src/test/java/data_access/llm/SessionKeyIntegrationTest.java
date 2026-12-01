package data_access.llm;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.KeyEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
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
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import app.AppBuilder;
import data_access.llm.LlmOpponentDataAccessObjectTest.ScriptedTransport;
import view.BotSettingsView;
import view.ViewManager;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static support.AnimatedPokerUi.click;
import static support.AnimatedPokerUi.enabled;
import static support.AnimatedPokerUi.key;

class SessionKeyIntegrationTest {
    private static final String TEST_KEY = "offline-session-fixture";

    private final MemoryKeyStore keys = new MemoryKeyStore();

    @TempDir
    Path data;

    @Test
    void keyEnteredDuringAHandReachesTheRequestAndStaysInThatSession() throws Exception {
        ScriptedTransport transport = ScriptedTransport.answering("{\"action\":\"FOLD\",\"amount\":0}");
        LlmOpponentDataAccessObject opponent = newOpponent(transport);
        ViewManager app = onEdt(() -> {
            ViewManager application = AppBuilder.createApplication(data, opponent);
            click(application, "Play");
            return application;
        });
        awaitEnabled(app, "Call 5");
        onEdt(() -> {
            click(app, "Back to Menu");
            openKeySettings(app);
            JPasswordField field = passwordField(app);
            assertTrue(field.echoCharIsSet());
            assertFalse(opponent.isConfigured());
            assertFalse(rememberBox(app).isSelected());
            field.setText(TEST_KEY);
            clickButton(app, "Use for this session");
            assertEquals(0, field.getPassword().length);
            assertTrue(opponent.isConfigured());
            click(app, "Back to Opponent Settings");
            return null;
        });
        awaitOnEdt(() -> !profile(app).getChosenStyle().isEmpty(), "loaded opponent profile");
        onEdt(() -> {
            key(app, KeyEvent.VK_RIGHT);
            assertTrue(profile(app).hasUnsavedChanges());
            click(app, "Save");
            return null;
        });
        awaitOnEdt(() -> profile(app).isShowingSaved(), "saved opponent profile");
        onEdt(() -> {
            click(app, "Back to Menu");
            click(app, "Play");
            return null;
        });
        awaitEnabled(app, "Call 5");
        onEdt(() -> {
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
            openKeySettings(restarted);
            assertEquals(0, passwordField(restarted).getPassword().length);
            assertFalse(freshOpponent.isConfigured());
            assertTrue(opponent.isConfigured());

            click(app, "Back to Menu");
            openKeySettings(app);
            assertEquals(0, passwordField(app).getPassword().length);
            clickButton(app, "Clear session key");
            assertFalse(opponent.isConfigured());
            return null;
        });
        assertEquals(1, transport.calls());
    }

    @Test
    void rememberedKeyWorksAfterRestartUntilForgotten() throws Exception {
        ScriptedTransport transport = ScriptedTransport.answering("{\"action\":\"FOLD\",\"amount\":0}");
        ViewManager first = submitRememberedKey(transport);
        awaitStatus(first, "Key saved on this device.");
        assertArrayEquals(TEST_KEY.toCharArray(), keys.load());

        ViewManager restarted = onEdt(() -> AppBuilder.createApplication(data, newOpponent(transport)));
        playFirstHand(restarted);
        assertEquals(1, transport.calls());
        assertEquals(TEST_KEY, transport.lastHeaders().get("x-api-key"));

        onEdt(() -> {
            click(restarted, "Back to Menu");
            openKeySettings(restarted);
            assertEquals(0, passwordField(restarted).getPassword().length);
            clickButton(restarted, "Forget saved key");
            return null;
        });
        awaitStatus(restarted, "Saved key removed. Any key entered for this session stays active.");
        assertEquals(0, keys.load().length);
        assertFalse(newOpponent(transport).isConfigured());

        String startupKey = "offline-startup-fixture";
        LlmSettings settings = LlmSettings.load(Map.of(LlmSettings.API_KEY_VARIABLE, startupKey),
                data.resolve("llm.properties"));
        ViewManager afterForget = onEdt(() -> AppBuilder.createApplication(data,
                new LlmOpponentDataAccessObject(settings, transport, System::nanoTime, keys)));
        playFirstHand(afterForget);
        assertEquals(2, transport.calls());
        assertEquals(startupKey, transport.lastHeaders().get("x-api-key"));
    }

    @Test
    void failedRememberReportsTheFailureAndTheKeyStillWorksForThisSession() throws Exception {
        keys.refuseSave = true;
        ScriptedTransport transport = ScriptedTransport.answering("{\"action\":\"FOLD\",\"amount\":0}");
        ViewManager app = submitRememberedKey(transport);
        awaitStatus(app, "Session key set. Could not save it on this device.");
        onEdt(() -> {
            assertEquals(0, passwordField(app).getPassword().length);
            click(app, "Back to Opponent Settings");
            click(app, "Back to Menu");
            return null;
        });
        playFirstHand(app);
        assertEquals(1, transport.calls());
        assertEquals(TEST_KEY, transport.lastHeaders().get("x-api-key"));
        assertFalse(newOpponent(transport).isConfigured());
    }

    private ViewManager submitRememberedKey(LlmTransport transport) throws Exception {
        return onEdt(() -> {
            ViewManager app = AppBuilder.createApplication(data, newOpponent(transport));
            openKeySettings(app);
            JCheckBox remember = rememberBox(app);
            assertFalse(remember.isSelected());
            remember.doClick(0);
            passwordField(app).setText(TEST_KEY);
            clickButton(app, "Save and use key");
            return app;
        });
    }

    private static void playFirstHand(ViewManager app) throws Exception {
        onEdt(() -> {
            click(app, "Play");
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
        return new LlmOpponentDataAccessObject(settings, transport, System::nanoTime, keys);
    }

    private static void openKeySettings(ViewManager app) {
        click(app, "Opponent Settings");
        click(app, "Provider & API Key");
    }

    private static BotSettingsView profile(ViewManager app) {
        return (BotSettingsView) app.getActiveView();
    }

    private static JPasswordField passwordField(ViewManager app) {
        return visible(app).filter(JPasswordField.class::isInstance).map(JPasswordField.class::cast)
                .findFirst().orElseThrow();
    }

    private static JCheckBox rememberBox(ViewManager app) {
        return visible(app).filter(JCheckBox.class::isInstance).map(JCheckBox.class::cast)
                .filter(box -> "Remember on this device".equals(box.getText())).findFirst().orElseThrow();
    }

    private static void clickButton(ViewManager app, String caption) {
        JButton button = buttons(app, caption).findFirst()
                .orElseThrow(() -> new AssertionError("Missing visible button: " + caption));
        assertTrue(button.isEnabled(), caption);
        button.doClick(0);
    }

    private static void awaitEnabled(ViewManager app, String caption) throws Exception {
        awaitOnEdt(() -> enabled(app, caption), caption);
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

    /** Shared by application instances within a test, in place of the operating system's credential store. */
    private static final class MemoryKeyStore implements SavedApiKeyStore {
        private char[] saved = new char[0];
        private boolean refuseSave;

        @Override
        public synchronized char[] load() {
            return saved.clone();
        }

        @Override
        public synchronized void save(char[] key) {
            if (refuseSave) {
                throw new IllegalStateException("Test credential store is locked");
            }
            saved = key.clone();
        }

        @Override
        public synchronized void delete() {
            saved = new char[0];
        }
    }
}
