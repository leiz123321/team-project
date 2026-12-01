package app;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.KeyEvent;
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

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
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
import entity.strategy.BotStrategyFactory;
import use_case.calculate_equity.CalculateEquityOutputData;
import use_case.view_history.HandDetailData;
import use_case.view_history.HandSummaryData;
import use_case.view_history.ViewHistoryOutputData;
import view.BotSettingsView;
import view.EquityView;
import view.HistoryView;
import view.MainMenuView;
import view.ViewManager;

import static support.AnimatedPokerUi.click;
import static support.AnimatedPokerUi.enabled;
import static support.AnimatedPokerUi.key;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MainMenuIntegrationTest {
    @TempDir
    Path data;

    @Test
    void theMenuHasPlayOpponentAndQuitAndAcceptsAnotherTeamScreen() throws Exception {
        onEdt(() -> {
            ViewManager app = AppBuilder.createApplication(data, (context, profile) -> Action.fold());
            MainMenuView menu = (MainMenuView) app.getActiveView();
            assertEquals(0, menu.getChosenItem());
            key(app, KeyEvent.VK_UP);
            assertEquals(2, menu.getChosenItem(), "Quit follows Play and Opponent");
            key(app, KeyEvent.VK_DOWN);
            assertEquals(0, menu.getChosenItem());

            JPanel teamScreen = new JPanel();
            app.addScreen("Team page", teamScreen);
            key(app, KeyEvent.VK_UP);
            assertEquals(3, menu.getChosenItem(), "Quit stays last after adding a screen");
            key(app, KeyEvent.VK_UP);
            key(app, KeyEvent.VK_ENTER);
            assertTrue(SwingUtilities.isDescendingFrom(teamScreen, app.getActiveView()));
            key(app, KeyEvent.VK_ESCAPE);
            assertEquals(menu, app.getActiveView());
            return null;
        });
    }

    @Test
    void aTeamHistoryImplementationReceivesTheHandSelectedByItsScreen() throws Exception {
        String id = "hand-17";
        String playedAt = "2026-11-13T02:15:30Z";
        List<String> playerCards = List.of("A♠", "K♥");
        HandSummaryData summary = new HandSummaryData(id, playedAt, 5, HandSummaryData.RESULT_WON,
                playerCards, List.of());
        HandDetailData detail = new HandDetailData(id, playedAt, List.of("You", "Opponent"),
                List.of(playerCards, List.of("2♣", "3♦")), List.of(), List.of("PREFLOP: Opponent FOLD"),
                "You", List.of(5, -5));
        OptionalScreens optional = new OptionalScreens().withHistory(output -> input ->
                output.prepareSuccessView(new ViewHistoryOutputData(List.of(summary),
                        id.equals(input.getSelectedId()) ? detail : null)));
        ViewManager app = openOnlyOptionalScreen(optional);
        HistoryView history = onEdt(() -> (HistoryView) app.getActiveView());
        await(() -> id.equals(history.getShownHandId()), "selected hand from the supplied history use case");
        assertEquals(1, onEdt(history::getHandCount));
        assertNull(onEdt(() -> app.getView("equity")));
    }

    @Test
    void aTeamOddsImplementationReceivesTheCardsEnteredOnItsScreen() throws Exception {
        List<String> holeCards = List.of("AS", "AH");
        AtomicReference<List<String>> received = new AtomicReference<>();
        OptionalScreens optional = new OptionalScreens().withEquity(output -> input -> {
            received.set(input.getHoleCards());
            if (input.getHoleCards().equals(holeCards) && input.getBoardCards().isEmpty()) {
                output.prepareSuccessView(new CalculateEquityOutputData(List.of("A♠", "A♥"), List.of(), "PREFLOP",
                        0.82, 0.01, 0.17, false));
            }
            else {
                output.prepareFailView("Enter two hole cards.");
            }
        });
        ViewManager app = openOnlyOptionalScreen(optional);
        EquityView odds = onEdt(() -> {
            EquityView screen = (EquityView) app.getActiveView();
            key(app, KeyEvent.VK_A);
            key(app, KeyEvent.VK_S);
            key(app, KeyEvent.VK_A);
            key(app, KeyEvent.VK_H);
            return screen;
        });
        await(odds::isShowingResult, "result returned by the supplied odds use case");
        assertEquals(holeCards, received.get());
        assertNull(onEdt(() -> app.getView("history")));
    }

    private ViewManager openOnlyOptionalScreen(OptionalScreens optional) throws Exception {
        return onEdt(() -> {
            ViewManager app = AppBuilder.createApplication(data, (context, profile) -> Action.fold(), optional);
            MainMenuView menu = (MainMenuView) app.getActiveView();
            key(app, KeyEvent.VK_UP);
            assertEquals(3, menu.getChosenItem(), "Only the supplied screen has been added before Quit");
            key(app, KeyEvent.VK_UP);
            key(app, KeyEvent.VK_ENTER);
            return app;
        });
    }

    @Test
    void providerSelectedDuringAHandPlaysTheNextTurnAndIsLoadedOnRestart() throws Exception {
        RecordingOpponent anthropic = new RecordingOpponent(LlmProviders.anthropic());
        RecordingOpponent gemini = new RecordingOpponent(LlmProviders.gemini());
        Path preference = data.resolve("llm-provider");
        List<LlmOpponentDataAccessObject> available = List.of(anthropic, gemini);
        LlmOpponentProviders opponents = new LlmOpponentProviders(preference, available);
        String originalProvider = opponents.selectedProvider();
        ViewManager app = onEdt(() -> {
            ViewManager application = AppBuilder.createApplication(data, opponents);
            click(application, "Play");
            return application;
        });
        await(() -> enabled(app, "Call 5"), "human turn after the deal");
        onEdt(() -> {
            click(app, "Back to Menu");
            click(app, "Opponent");
            click(app, "Provider & API Key");
            providerSelector(app).setSelectedItem(LlmProviders.gemini().displayName());
            return null;
        });
        await(() -> providerSelector(app).isEnabled() && shows(app, "Provider selected."), "stored provider choice");
        onEdt(() -> {
            click(app, "Back to Opponent Settings");
            click(app, "Back to Menu");
            click(app, "Play");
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
            click(application, "Opponent");
            click(application, "Provider & API Key");
            providerSelector(application).setSelectedItem(LlmProviders.gemini().displayName());
            return application;
        });
        await(() -> providerSelector(app).isEnabled() && shows(app, "Provider selected for this session only."),
                "selection failure reported without losing the active provider");
        assertEquals(LlmProviders.gemini().displayName(), opponents.selectedProvider());
        assertEquals(LlmProviders.gemini().displayName(), onEdt(() -> providerSelector(app).getSelectedItem()));
        assertEquals(LlmProviders.anthropic().displayName(), new LlmOpponentProviders(data).selectedProvider());
    }

    private final class RecordingOpponent extends LlmOpponentDataAccessObject {
        private final AtomicInteger turns = new AtomicInteger();
        private int forgotten;

        private RecordingOpponent(LlmProvider provider) {
            super(provider, data.resolve("llm.properties"));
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
        ViewManager app = openSettings();
        awaitSettings(app, "Balanced", 50);
        saveSettings(app, "Tight", 73);
        onEdt(() -> {
            choosePercent(settings(app), 20);
            assertTrue(settings(app).hasUnsavedChanges());
            click(app, "Back to Menu");
            click(app, "Opponent");
            return null;
        });
        awaitSettings(app, "Tight", 73);
        awaitSettings(openSettings(), "Tight", 73);
    }

    @Test
    void changingOnlyTheStylePreservesFractionalPercentInAnExistingProfile() throws Exception {
        FileBotProfileDataAccessObject profiles = new FileBotProfileDataAccessObject(data.resolve("bot_profile.json"));
        profiles.save(new BotProfile("Balanced", 0.375));
        ViewManager app = openSettings();
        awaitSettings(app, "Balanced", 38);
        onEdt(() -> {
            chooseStyle(settings(app), "Tight");
            click(app, "Save");
            return null;
        });
        await(() -> settings(app).isShowingSaved(), "style saved");
        assertProfile(profiles.load(), "Tight", 0.375);
        saveSettings(app, "Tight", 73);
        assertProfile(profiles.load(), "Tight", 0.73);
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
            return application;
        });
        await(() -> enabled(app, "Call 5"), "human turn after the first deal");
        onEdt(() -> {
            click(app, "Back to Menu");
            click(app, "Opponent");
            return null;
        });
        awaitSettings(app, "Balanced", 50);
        saveSettings(app, "Aggressive", 61);
        onEdt(() -> {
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

    private ViewManager openSettings() throws Exception {
        return onEdt(() -> {
            ViewManager app = AppBuilder.createApplication(data, (context, profile) -> Action.fold());
            click(app, "Opponent");
            return app;
        });
    }

    private static BotSettingsView settings(ViewManager app) {
        return (BotSettingsView) app.getActiveView();
    }

    private static void saveSettings(ViewManager app, String style, int percent) throws Exception {
        onEdt(() -> {
            BotSettingsView screen = settings(app);
            chooseStyle(screen, style);
            choosePercent(screen, percent);
            assertTrue(screen.hasUnsavedChanges());
            click(app, "Save");
            return null;
        });
        await(() -> settings(app).isShowingSaved(), "saved opponent profile");
    }

    private static void chooseStyle(BotSettingsView screen, String style) {
        int index = BotStrategyFactory.styleNames().indexOf(style);
        assertTrue(index >= 0);
        clickPoint(screen, screen.stylePoint(index));
    }

    private static void choosePercent(BotSettingsView screen, int percent) {
        clickPoint(screen, screen.railPoint(percent));
        assertEquals(percent, screen.getChosenAggression());
    }

    private static void clickPoint(BotSettingsView screen, double[] point) {
        screen.clickAt(point[0], point[1]);
    }

    private static void awaitSettings(ViewManager app, String style, int percent) throws Exception {
        await(() -> style.equals(settings(app).getChosenStyle()) && settings(app).getChosenAggression() == percent,
                "loaded opponent settings");
    }

    private static JComboBox<?> providerSelector(ViewManager app) {
        return (JComboBox<?>) visible(app, JLabel.class).filter(label -> "LLM provider".equals(label.getText()))
                .findFirst().orElseThrow().getLabelFor();
    }

    private static boolean shows(ViewManager app, String message) {
        return visible(app, JLabel.class).anyMatch(label -> message.equals(label.getText()));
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
