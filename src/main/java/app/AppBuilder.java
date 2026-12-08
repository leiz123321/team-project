package app;

import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import javax.swing.SwingUtilities;

import data_access.llm.LlmOpponentDataAccessObject;
import data_access.llm.LlmOpponentProviders;
import entity.strategy.BotStrategyFactory;
import interface_adapter.calculate_equity.CalculateEquityController;
import interface_adapter.calculate_equity.CalculateEquityPresenter;
import interface_adapter.calculate_equity.CalculateEquityViewModel;
import interface_adapter.calculate_equity.RandomCards;
import use_case.calculate_equity.CalculateEquityInteractor;
import interface_adapter.configure_bot.ProviderSettingsController;
import interface_adapter.configure_bot.ProviderSettingsPresenter;
import interface_adapter.configure_bot.ProviderSettingsViewModel;
import use_case.configure_bot.ProviderSettingsDataAccessInterface;
import use_case.configure_bot.ProviderSettingsInteractor;
import use_case.opponent_action.OpponentActionDecisionDataAccessInterface;
import view.BotSettingsView;
import view.EquityView;
import view.GameTableView;
import view.HistoryView;
import view.ViewManager;

/**
 * Connects each team screen to the same running game.
 */
public class AppBuilder {
    private static final Path DATA_DIRECTORY = Path.of("data");
    private static final String HISTORY_FILE = "hand_history.json";
    private static final String PROFILE_FILE = "bot_profile.json";

    public static ViewManager createApplication() {
        return createApplication(DATA_DIRECTORY, new LlmOpponentProviders(DATA_DIRECTORY));
    }

    public static ViewManager createApplication(
            Path dataDirectory, OpponentActionDecisionDataAccessInterface decisions) {
        PokerSession session = new PokerSession(dataDirectory.resolve(HISTORY_FILE),
                dataDirectory.resolve(PROFILE_FILE), decisions);
        ViewManager screens = new ViewManager();
        GameTableView table = createTable(session);
        screens.addScreen("Play", table, table::refreshOpponentMode);
        screens.addScreen("Opponent Settings", createSettingsView(session, decisions, table),
                session.configureBot::load);
        screens.addScreen("Chance of Winning", createEquityView());
        HistoryView history = new HistoryView(session.historyModel, session.viewHistory);
        screens.addScreen("Hand History", history, history::refresh);
        return screens;
    }

    private static BotSettingsView createSettingsView(
            PokerSession session, OpponentActionDecisionDataAccessInterface decisions, GameTableView table) {
        List<String> styles = BotStrategyFactory.styleNames();
        ProviderSettingsDataAccessInterface settings;
        if (decisions instanceof ProviderSettingsDataAccessInterface) {
            settings = (ProviderSettingsDataAccessInterface) decisions;
        } else if (decisions instanceof LlmOpponentDataAccessObject) {
            settings = new LlmOpponentProviders(null,
                    List.of((LlmOpponentDataAccessObject) decisions));
        } else {
            return new BotSettingsView(session.configureBot, session.settingsModel, styles);
        }
        ProviderSettingsViewModel providerModel = new ProviderSettingsViewModel();
        ProviderSettingsInteractor configureProvider = new ProviderSettingsInteractor(settings,
                new ProviderSettingsPresenter(providerModel));
        BotSettingsView settingsView = new BotSettingsView(session.configureBot, session.settingsModel, styles,
                new ProviderSettingsController(configureProvider), providerModel);
        // A background credential update can finish after the player returns to the table.
        providerModel.addPropertyChangeListener(event -> SwingUtilities.invokeLater(() -> {
            if (table.isShowing()) {
                table.refreshOpponentMode();
            }
        }));
        return settingsView;
    }

    public static GameTableView createTable() {
        return createTable(DATA_DIRECTORY.resolve(HISTORY_FILE),
                new LlmOpponentProviders(DATA_DIRECTORY));
    }

    /**
     * Creates a standalone table using the supplied history file and opponent.
     *
     * @param historyFile the file
     * @param decisions the decisions
     * @return a standalone table
     */
    public static GameTableView createTable(Path historyFile,
                                            OpponentActionDecisionDataAccessInterface decisions) {
        GameTableView table = createTable(new PokerSession(historyFile,
                historyFile.resolveSibling(PROFILE_FILE), decisions));
        table.refreshOpponentMode();
        return table;
    }

    private static GameTableView createTable(PokerSession session) {
        return new GameTableView(session.tableModel, session.startHand,
                session.playerAction, session.opponentAction);
    }

    /**
     * Creates the chance-of-winning screen and connects it to its use case. It
     * needs nothing from the game being played, so it does not use the session.
     */
    public static EquityView createEquityView() {
        CalculateEquityViewModel model = new CalculateEquityViewModel();
        CalculateEquityInteractor interactor =
                new CalculateEquityInteractor(new CalculateEquityPresenter(model));
        return new EquityView(model, new CalculateEquityController(interactor),
                new RandomCards(new Random()));
    }
}
