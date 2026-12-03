package app;

import java.awt.event.HierarchyEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import data_access.llm.LlmOpponentDataAccessObject;
import data_access.llm.LlmOpponentProviders;
import entity.strategy.BotStrategyFactory;
import interface_adapter.ViewManagerModel;
import interface_adapter.calculate_equity.CalculateEquityController;
import interface_adapter.calculate_equity.CalculateEquityPresenter;
import interface_adapter.calculate_equity.CalculateEquityViewModel;
import interface_adapter.calculate_equity.RandomCards;
import interface_adapter.configure_bot.ProviderSettingsController;
import interface_adapter.configure_bot.ProviderSettingsPresenter;
import interface_adapter.configure_bot.ProviderSettingsViewModel;
import use_case.calculate_equity.CalculateEquityInteractor;
import use_case.configure_bot.ProviderSettingsDataAccessInterface;
import use_case.configure_bot.ProviderSettingsInteractor;
import use_case.opponent_action.OpponentActionDecisionDataAccessInterface;
import view.BotSettingsView;
import view.EquityView;
import view.GameTableView;
import view.MainMenuView;
import view.ProviderSettingsScreen;
import view.UseCaseQueue;
import view.ViewManager;

/** Connects the animated screens to one team poker session. */
public class AppBuilder {
    private static final Path DATA_DIRECTORY = Path.of("data");
    private static final String HISTORY_FILE = "hand_history.json";
    private static final String PROFILE_FILE = "bot_profile.json";

    public static ViewManager createApplication() {
        return createApplication(new OptionalScreens());
    }

    /** Starts the normal game with the additional team use cases supplied by the caller. */
    public static ViewManager createApplication(OptionalScreens optional) {
        return createApplication(DATA_DIRECTORY, new LlmOpponentProviders(DATA_DIRECTORY), optional);
    }

    public static ViewManager createApplication(Path dataDirectory, OpponentActionDecisionDataAccessInterface decisions) {
        return createApplication(dataDirectory, decisions, new OptionalScreens());
    }

    public static ViewManager createApplication(Path dataDirectory, OpponentActionDecisionDataAccessInterface decisions,
                                               OptionalScreens optional) {
        PokerSession session = new PokerSession(dataDirectory.resolve(HISTORY_FILE),
                dataDirectory.resolve(PROFILE_FILE), decisions);
        ViewManagerModel navigation = new ViewManagerModel();
        ViewManager screens = new ViewManager(navigation);
        UseCaseQueue otherScreens = UseCaseQueue.background();
        ProviderSettingsViewModel provider = addProviderSettings(screens, navigation, decisions);
        BotSettingsView settings = new BotSettingsView(navigation, session.settingsModel, session.configureBot,
                otherScreens, BotStrategyFactory.styleNames(), provider);

        screens.addScreen("Play", createTable(session, navigation),
                () -> MainMenuView.playNote(session.tableModel.getState()));
        screens.addScreen("Opponent", settings,
                () -> MainMenuView.opponentNote(session.settingsModel.getState().getStyleName(),
                        (int) Math.round(session.settingsModel.getState().getAggression() * 100)));
        screens.addScreen("Chance of Winning", createEquityView());
        optional.register(screens);
        session.tableModel.addPropertyChangeListener(event -> screens.refreshMenuNotes());
        screens.setOnMenuOpen(() -> otherScreens.submit(() -> {
            session.configureBot.load();
            screens.refreshMenuNotes();
        }));
        return screens;
    }

    private static ProviderSettingsViewModel addProviderSettings(ViewManager screens, ViewManagerModel navigation,
            OpponentActionDecisionDataAccessInterface decisions) {
        ProviderSettingsDataAccessInterface settings;
        if (decisions instanceof ProviderSettingsDataAccessInterface) {
            settings = (ProviderSettingsDataAccessInterface) decisions;
        }
        else if (decisions instanceof LlmOpponentDataAccessObject) {
            settings = new LlmOpponentProviders(null, List.of((LlmOpponentDataAccessObject) decisions));
        }
        else {
            return null;
        }
        ProviderSettingsViewModel model = new ProviderSettingsViewModel();
        ProviderSettingsController controller = new ProviderSettingsController(new ProviderSettingsInteractor(settings,
                new ProviderSettingsPresenter(model)));
        screens.addView(new ProviderSettingsScreen(navigation, controller, model));
        return model;
    }

    public static GameTableView createTable() {
        return createTable(DATA_DIRECTORY.resolve(HISTORY_FILE), new LlmOpponentProviders(DATA_DIRECTORY));
    }

    /** A standalone animated table starts when its host shows it and resumes when shown again. */
    public static GameTableView createTable(Path historyFile, OpponentActionDecisionDataAccessInterface decisions) {
        PokerSession session = new PokerSession(historyFile, historyFile.resolveSibling(PROFILE_FILE), decisions);
        GameTableView table = createTable(session, new ViewManagerModel());
        table.addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (table.isShowing()) {
                    table.onShow();
                }
                else {
                    table.onHide();
                }
            }
        });
        return table;
    }

    private static GameTableView createTable(PokerSession session, ViewManagerModel navigation) {
        return new GameTableView(session.tableModel, navigation, session.startHand, session.playerAction,
                session.opponentAction, UseCaseQueue.background());
    }

    /**
     * Creates the chance-of-winning screen and connects it to its use case. It
     * needs nothing from the game being played, so it does not use the session.
     */
    public static EquityView createEquityView() {
        CalculateEquityViewModel model = new CalculateEquityViewModel();
        CalculateEquityInteractor interactor = new CalculateEquityInteractor(new CalculateEquityPresenter(model));
        return new EquityView(model, new CalculateEquityController(interactor), new RandomCards(new Random()));
    }
}
