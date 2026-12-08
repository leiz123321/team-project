package app;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import data_access.FileBotProfileDataAccessObject;
import data_access.llm.LlmOpponentDataAccessObject;
import data_access.llm.LlmOpponentProviders;
import data_access.llm.LlmProvider;
import data_access.llm.LlmProviders;
import entity.Action;
import entity.BotProfile;
import entity.DecisionContext;
import view.ViewManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainMenuIntegrationTest {
    @TempDir
    Path data;

    @Test
    void providerSelectedDuringAHandPlaysTheNextTurnAndIsLoadedOnRestart() throws Exception {
        RecordingOpponent anthropic = new RecordingOpponent(LlmProviders.anthropic(), false);
        RecordingOpponent gemini = new RecordingOpponent(LlmProviders.gemini(), true);
        Path preference = data.resolve("llm-provider");
        List<LlmOpponentDataAccessObject> available = List.of(anthropic, gemini);
        LlmOpponentProviders opponents = new LlmOpponentProviders(preference, available);
        String originalProvider = opponents.selectedProvider();
        ViewManager app = onEdt(() -> {
            ViewManager application = AppBuilder.createApplication(data, opponents);
            click(application, "Play");
            click(application, "New Hand");
            return application;
        });
        await(() -> enabled(app, "Call 5") && shows(app, "Configured: Local"),
                "local mode before a provider has credentials");
        onEdt(() -> {
            click(app, "Back to Menu");
            click(app, "Opponent Settings");
            return null;
        });
        selectProvider(app, LlmProviders.gemini().displayName());
        await(() -> providerSelector(app).isEnabled() && shows(app, "Provider selected."), "stored provider choice");
        onEdt(() -> {
            click(app, "Back to Menu");
            click(app, "Play");
            return null;
        });
        await(() -> shows(app, "Configured: LLM"), "reopening Play refreshes the selected provider");
        onEdt(() -> {
            click(app, "Call 5");
            return null;
        });
        await(() -> enabled(app, "New Hand"), "opponent's fold");
        assertEquals(1, gemini.turns.get());
        assertEquals(0, anthropic.turns.get());
        // A credential command captured before switching still targets the original provider.
        opponents.forgetApiKey(originalProvider);
        assertEquals(1, anthropic.forgotten);
        assertEquals(0, gemini.forgotten);
        assertEquals(LlmProviders.gemini().id(), Files.readString(preference));
        assertEquals(LlmProviders.gemini().displayName(), new LlmOpponentProviders(data).selectedProvider());
    }

    @Test
    void unrecognizedPreferenceUsesDefaultAndUnwritablePreferenceStillAllowsSwitching() throws Exception {
        Path preference = data.resolve("llm-provider");
        Files.writeString(preference, "retired-provider");
        LlmOpponentProviders opponents = new LlmOpponentProviders(data);
        assertEquals(LlmProviders.anthropic().displayName(), opponents.selectedProvider());
        Files.delete(preference);
        Files.createDirectory(preference);
        Files.createFile(preference.resolve("occupied"));
        ViewManager app = onEdt(() -> {
            ViewManager application = AppBuilder.createApplication(data, opponents);
            click(application, "Opponent Settings");
            return application;
        });
        selectProvider(app, LlmProviders.gemini().displayName());
        await(() -> providerSelector(app).isEnabled() && shows(app, "Provider selected for this session only."),
                "selection failure reported without losing the active provider");
        assertEquals(LlmProviders.gemini().displayName(), opponents.selectedProvider());
        assertEquals(LlmProviders.gemini().displayName(), onEdt(() -> providerSelector(app).getSelectedItem()));
        assertEquals(LlmProviders.anthropic().displayName(), new LlmOpponentProviders(data).selectedProvider());
    }

    private final class RecordingOpponent extends LlmOpponentDataAccessObject {
        private final AtomicInteger turns = new AtomicInteger();
        private final boolean configured;
        private int forgotten;

        private RecordingOpponent(LlmProvider provider, boolean configured) {
            super(provider, data.resolve("llm.properties"));
            this.configured = configured;
        }

        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public Action decide(DecisionContext context, BotProfile profile) {
            turns.incrementAndGet();
            return Action.fold();
        }

        @Override
        public void forgetApiKey() {
            forgotten++;
        }
    }

    @Test
    void savedSettingsAreShownAfterReturningToTheMenuAndAfterRestart() throws Exception {
        onEdt(() -> {
            ViewManager app = AppBuilder.createApplication(data, (context, profile) -> Action.fold());
            click(app, "Opponent Settings");
            assertSettings(app, "Balanced", 50);
            saveSettings(app, "Tight", 73);
            // Leave an unsaved edit on the form so a stale display cannot pass as a reload.
            visibleSlider(app).setValue(20);
            click(app, "Back to Menu");
            click(app, "Opponent Settings");
            assertSettings(app, "Tight", 73);

            ViewManager restarted = AppBuilder.createApplication(data, (context, profile) -> Action.fold());
            click(restarted, "Opponent Settings");
            assertSettings(restarted, "Tight", 73);
            return null;
        });
    }

    @Test
    void changingOnlyTheStylePreservesFractionalPercentInAnExistingProfile() throws Exception {
        FileBotProfileDataAccessObject profiles = new FileBotProfileDataAccessObject(data.resolve("bot_profile.json"));
        profiles.save(new BotProfile("Balanced", 0.375));
        onEdt(() -> {
            ViewManager app = AppBuilder.createApplication(data, (context, profile) -> Action.fold());
            click(app, "Opponent Settings");
            visibleStyle(app).setSelectedItem("Tight");
            click(app, "Save");
            assertProfile(profiles.load(), "Tight", 0.375);
            visibleSlider(app).setValue(73);
            click(app, "Save");
            assertProfile(profiles.load(), "Tight", 0.73);
            return null;
        });
    }

    @Test
    void midHandSettingsChangeTakesEffectOnTheNextDeal() throws Exception {
        AtomicReference<BotProfile> used = new AtomicReference<>();
        ViewManager app = onEdt(() -> {
            ViewManager application = AppBuilder.createApplication(data, (context, profile) -> {
                used.set(profile);
                return Action.fold();
            });
            click(application, "Play");
            click(application, "New Hand");
            return application;
        });
        await(() -> enabled(app, "Call 5"), "human turn after the first deal");
        onEdt(() -> {
            click(app, "Back to Menu");
            click(app, "Opponent Settings");
            saveSettings(app, "Aggressive", 61);
            click(app, "Back to Menu");
            click(app, "Play");
            click(app, "Call 5");
            return null;
        });
        await(() -> enabled(app, "New Hand"), "opponent's fold in the original hand");
        assertProfile(used.getAndSet(null), "Balanced", 0.5);

        // The button rotates, so the opponent acts first when the second hand starts.
        onEdt(() -> {
            click(app, "New Hand");
            return null;
        });
        await(() -> enabled(app, "New Hand"), "opponent's fold in the second hand");
        assertProfile(used.get(), "Aggressive", 0.61);
    }

    private static void assertProfile(BotProfile profile, String style, double aggression) {
        assertNotNull(profile);
        assertEquals(style, profile.getStyleName());
        assertEquals(aggression, profile.getAggression(), 1e-9);
    }

    private static void saveSettings(ViewManager app, String style, int percent) {
        visibleStyle(app).setSelectedItem(style);
        visibleSlider(app).setValue(percent);
        click(app, "Save");
        assertTrue(visible(app, JLabel.class).anyMatch(
                label -> "Settings saved for the next hand.".equals(label.getText())));
    }

    private static void assertSettings(ViewManager app, String style, int percent) {
        assertEquals(style, visibleStyle(app).getSelectedItem());
        assertEquals(percent, visibleSlider(app).getValue());
    }

    private static JComboBox<?> visibleStyle(ViewManager app) {
        return visible(app, JComboBox.class).findFirst().orElseThrow();
    }

    private static void selectProvider(ViewManager app, String name) throws Exception {
        await(() -> enabled(app, "Use for this session"), "provider settings loaded");
        onEdt(() -> {
            providerSelector(app).setSelectedItem(name);
            return null;
        });
    }

    private static JComboBox<?> providerSelector(ViewManager app) {
        return (JComboBox<?>) visible(app, JLabel.class).filter(label -> "LLM provider".equals(label.getText()))
                .findFirst().orElseThrow().getLabelFor();
    }

    private static boolean shows(ViewManager app, String message) {
        return visible(app, JLabel.class).anyMatch(label -> message.equals(label.getText()));
    }

    private static JSlider visibleSlider(ViewManager app) {
        return visible(app, JSlider.class).findFirst().orElseThrow();
    }

    private static void click(ViewManager app, String title) {
        JButton button = buttons(app, title).findFirst()
                .orElseThrow(() -> new AssertionError("No visible button: " + title));
        assertTrue(button.isEnabled(), title);
        button.doClick(0);
    }

    private static boolean enabled(ViewManager app, String title) {
        return buttons(app, title).anyMatch(JButton::isEnabled);
    }

    private static Stream<JButton> buttons(ViewManager app, String title) {
        return visible(app, JButton.class).filter(button -> title.equals(button.getText()));
    }

    private static <T extends Component> Stream<T> visible(Component root, Class<T> type) {
        if (!root.isVisible()) {
            return Stream.empty();
        }
        Stream<T> matches = Stream.of(root).filter(type::isInstance).map(type::cast);
        if (root instanceof Container) {
            return Stream.concat(matches, Arrays.stream(((Container) root).getComponents())
                    .flatMap(child -> visible(child, type)));
        }
        return matches;
    }

    private static void await(BooleanSupplier condition, String description) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!onEdt(condition::getAsBoolean)) {
            assertTrue(System.nanoTime() < deadline, description);
            Thread.sleep(20);
        }
    }

    private static <T> T onEdt(Callable<T> operation) throws Exception {
        FutureTask<T> result = new FutureTask<>(operation);
        SwingUtilities.invokeAndWait(result);
        return result.get();
    }
}
