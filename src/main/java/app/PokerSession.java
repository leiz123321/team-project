package app;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;

import data_access.FileBotProfileDataAccessObject;
import data_access.FileHandHistoryDataAccessObject;
import data_access.InMemoryGameSessionDataAccessObject;
import interface_adapter.calculate_equity.CalculateEquityController;
import interface_adapter.calculate_equity.CalculateEquityPresenter;
import interface_adapter.calculate_equity.CalculateEquityViewModel;
import interface_adapter.configure_bot.ConfigureBotController;
import interface_adapter.configure_bot.ConfigureBotPresenter;
import interface_adapter.configure_bot.ConfigureBotViewModel;
import interface_adapter.opponent_action.OpponentActionController;
import interface_adapter.opponent_action.OpponentActionPresenter;
import interface_adapter.player_action.PlayerActionController;
import interface_adapter.player_action.PlayerActionPresenter;
import interface_adapter.start_hand.StartHandController;
import interface_adapter.start_hand.StartHandPresenter;
import interface_adapter.table.TableViewModel;
import interface_adapter.view_history.ViewHistoryController;
import interface_adapter.view_history.ViewHistoryPresenter;
import interface_adapter.view_history.ViewHistoryViewModel;
import use_case.calculate_equity.CalculateEquityInteractor;
import use_case.configure_bot.ConfigureBotInteractor;
import use_case.opponent_action.OpponentActionDecisionDataAccessInterface;
import use_case.opponent_action.OpponentActionInteractor;
import use_case.player_action.PlayerActionInteractor;
import use_case.start_hand.StartHandInteractor;
import use_case.view_history.ViewHistoryInteractor;

/** Controllers and observable models shared by the screens of one running game. */
public final class PokerSession {
    public final TableViewModel tableModel = new TableViewModel();
    public final ConfigureBotViewModel settingsModel = new ConfigureBotViewModel();
    public final ViewHistoryViewModel historyModel = new ViewHistoryViewModel();
    public final CalculateEquityViewModel equityModel = new CalculateEquityViewModel();
    public final ViewHistoryController viewHistory;
    public final CalculateEquityController calculateEquity;
    public final StartHandController startHand;
    public final PlayerActionController playerAction;
    public final OpponentActionController opponentAction;
    public final ConfigureBotController configureBot;

    public PokerSession(Path historyFile, Path profileFile, OpponentActionDecisionDataAccessInterface decisions) {
        InMemoryGameSessionDataAccessObject game = new InMemoryGameSessionDataAccessObject();
        FileHandHistoryDataAccessObject history = new FileHandHistoryDataAccessObject(historyFile);
        FileBotProfileDataAccessObject profiles = new FileBotProfileDataAccessObject(profileFile);
        Random random = new Random();
        Clock clock = Clock.systemUTC();
        Supplier<String> handIds = () -> UUID.randomUUID().toString();

        viewHistory = new ViewHistoryController(new ViewHistoryInteractor(history::loadAll,
                new ViewHistoryPresenter(historyModel)));
        calculateEquity = new CalculateEquityController(new CalculateEquityInteractor(
                new CalculateEquityPresenter(equityModel)));
        startHand = new StartHandController(new StartHandInteractor(game, profiles::loadForPlay,
                new StartHandPresenter(tableModel), random));
        playerAction = new PlayerActionController(new PlayerActionInteractor(game, history,
                new PlayerActionPresenter(tableModel), handIds, clock));
        opponentAction = new OpponentActionController(new OpponentActionInteractor(game, history, profiles, decisions,
                new OpponentActionPresenter(tableModel), random, handIds, clock));
        configureBot = new ConfigureBotController(new ConfigureBotInteractor(profiles,
                new ConfigureBotPresenter(settingsModel)));
    }
}
