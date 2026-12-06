package interface_adapter.view_history;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import use_case.view_history.HandResult;
import use_case.view_history.HandSummary;
import use_case.view_history.ViewHistoryHandOutputData;
import use_case.view_history.ViewHistoryListOutputData;
import use_case.view_history.ViewHistoryOutputBoundary;

/**
 * Shows the result of the use case "Review past hands" on the hand history
 * screen, by turning the output into text and publishing a new state to the
 * view model.
 */
public class ViewHistoryPresenter implements ViewHistoryOutputBoundary {
    private static final String DATE_PATTERN = "yyyy-MM-dd HH:mm";
    private static final String ROW = "%s   %s   %s";
    private static final String TITLE = "Hand played %s";
    private static final String YOUR_CARDS = "Your cards: %s";
    private static final String OPPONENT_CARDS = "%s's cards: %s";
    private static final String BOARD = "Community cards: %s";
    private static final String NO_BOARD = "none (the hand ended before the flop)";
    private static final String WON = "You won the pot (%s).";
    private static final String LOST = "%s won the pot (%s).";
    private static final String SPLIT = "The pot was split (%s).";

    private final ViewHistoryViewModel viewModel;
    private final DateTimeFormatter dates;

    /**
     * Creates the presenter, showing times in the given time zone.
     *
     * @param viewModel the view model of the hand history screen
     * @param zone the time zone the dates are shown in
     * @throws IllegalArgumentException if an argument is null
     */
    public ViewHistoryPresenter(ViewHistoryViewModel viewModel, ZoneId zone) {
        if (viewModel == null || zone == null) {
            throw new IllegalArgumentException("viewModel and zone must not be null");
        }
        this.viewModel = viewModel;
        this.dates = DateTimeFormatter.ofPattern(DATE_PATTERN, Locale.ROOT).withZone(zone);
    }

    /**
     * Shows the list of hands. Any hand shown before is no longer selected,
     * because the list may have changed since.
     */
    @Override
    public void prepareListView(ViewHistoryListOutputData outputData) {
        List<String> ids = new ArrayList<>();
        List<String> rows = new ArrayList<>();
        for (HandSummary hand : outputData.getHands()) {
            ids.add(hand.getHandId());
            rows.add(String.format(ROW, date(hand), resultWord(hand.getResult()),
                    chips(hand.getChipChange())));
        }
        publish(new ViewHistoryState.Builder().setList(ids, rows).build());
    }

    /**
     * Shows the details of one hand next to the list that is already shown.
     */
    @Override
    public void prepareHandView(ViewHistoryHandOutputData outputData) {
        HandSummary summary = outputData.getSummary();
        String board = NO_BOARD;
        if (!outputData.getBoardCards().isEmpty()) {
            board = String.join(" ", outputData.getBoardCards());
        }
        ViewHistoryState state = this.viewModel.getState().toBuilder()
                .setDetails(summary.getHandId(),
                        String.format(TITLE, date(summary)),
                        String.format(YOUR_CARDS, outputData.getHumanCards()),
                        String.format(OPPONENT_CARDS, outputData.getOpponentName(),
                        outputData.getOpponentCards()),
                        String.format(BOARD, board),
                        outputData.getActions(),
                        outcome(summary, outputData.getWinnerName()))
                .setMessage("")
                .build();
        publish(state);
    }

    @Override
    public void prepareEmptyView(String message) {
        publish(new ViewHistoryState.Builder().setMessage(message).build());
    }

    /**
     * Shows why the request could not be carried out. The list stays as it
     * was, but no hand is selected any more.
     */
    @Override
    public void prepareFailView(String message) {
        publish(this.viewModel.getState().toBuilder().clearDetails().setMessage(message).build());
    }

    private String date(HandSummary hand) {
        return this.dates.format(hand.getPlayedAt());
    }

    private static String resultWord(HandResult result) {
        switch (result) {
            case WON:
                return "Won";
            case LOST:
                return "Lost";
            default:
                return "Split";
        }
    }

    private static String outcome(HandSummary summary, String winnerName) {
        String chips = chips(summary.getChipChange());
        switch (summary.getResult()) {
            case WON:
                return String.format(WON, chips);
            case LOST:
                return String.format(LOST, winnerName, chips);
            default:
                return String.format(SPLIT, chips);
        }
    }

    /** Writes a chip change with its sign, for example "+50 chips" or "-20 chips". */
    static String chips(int change) {
        return String.format(Locale.ROOT, "%+d chips", change);
    }

    private void publish(ViewHistoryState state) {
        this.viewModel.setState(state);
        this.viewModel.firePropertyChanged();
    }
}
