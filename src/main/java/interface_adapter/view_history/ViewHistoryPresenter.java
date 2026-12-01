package interface_adapter.view_history;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import use_case.view_history.HandDetailData;
import use_case.view_history.HandSummaryData;
import use_case.view_history.ViewHistoryOutputBoundary;
import use_case.view_history.ViewHistoryOutputData;

/**
 * Shows the result of the use case "Review past hands" on the history
 * screen, by publishing a new state to the {@link ViewHistoryViewModel}.
 * Times become dates in the time zone of the computer, chip changes get their
 * sign, card text becomes picture ids, and the action log of the selected
 * hand becomes its story street by street.
 */
public class ViewHistoryPresenter implements ViewHistoryOutputBoundary {
    private static final String DATE_PATTERN = "yyyy-MM-dd HH:mm";
    private static final String NOTHING = "";
    private static final String SPLIT_OUTCOME = "The pot was split.";
    private static final String ONE_CHIP = "1 chip";
    private static final String CHIPS = " chips";

    private final ViewHistoryViewModel viewModel;
    private final DateTimeFormatter dateFormat;

    /**
     * Creates a presenter that shows times in the time zone of the computer.
     *
     * @param viewModel the view model of the history screen
     * @throws IllegalArgumentException if viewModel is null
     */
    public ViewHistoryPresenter(ViewHistoryViewModel viewModel) {
        this(viewModel, ZoneId.systemDefault());
    }

    /**
     * Creates a presenter that shows times in the given time zone.
     *
     * @param viewModel the view model of the history screen
     * @param zone the time zone to show times in; tests pass a fixed one
     * @throws IllegalArgumentException if an argument is null
     */
    public ViewHistoryPresenter(ViewHistoryViewModel viewModel, ZoneId zone) {
        if (viewModel == null || zone == null) {
            throw new IllegalArgumentException("viewModel and zone must not be null");
        }
        this.viewModel = viewModel;
        this.dateFormat = DateTimeFormatter.ofPattern(DATE_PATTERN, Locale.ROOT).withZone(zone);
    }

    @Override
    public void prepareSuccessView(ViewHistoryOutputData outputData) {
        List<HandSummaryView> hands = new ArrayList<>();
        for (HandSummaryData hand : outputData.getHands()) {
            hands.add(lineOf(hand));
        }
        HandDetailView selectedHand = null;
        if (outputData.hasSelectedHand()) {
            selectedHand = detailOf(outputData.getSelectedHand(), outputData.getHands());
        }
        publish(new ViewHistoryState(hands, selectedHand, NOTHING));
    }

    /**
     * Replaces the previous list and detail with the result of the failed request.
     *
     * @param errorMessage the reason, as a sentence for the user
     */
    @Override
    public void prepareFailView(String errorMessage) {
        publish(new ViewHistoryState(List.of(), null, errorMessage));
    }

    private HandSummaryView lineOf(HandSummaryData hand) {
        return new HandSummaryView(hand.getId(), dateOf(hand.getPlayedAt()), hand.getResult(),
                HistoryFormat.headingOf(hand.getResult()), hand.getHumanChipChange(),
                HistoryFormat.signedChips(hand.getHumanChipChange()), hand.getHumanCards(),
                HistoryFormat.cardIds(hand.getHumanCards()), hand.getBoardCards(),
                HistoryFormat.cardIds(hand.getBoardCards()));
    }

    private HandDetailView detailOf(HandDetailData hand, List<HandSummaryData> summaries) {
        List<HandPlayerView> players = new ArrayList<>();
        for (int i = 0; i < hand.getPlayerNames().size(); i++) {
            String name = hand.getPlayerNames().get(i);
            List<String> cards = hand.getHoleCards().get(i);
            int chipChange = hand.getChipChanges().get(i);
            players.add(new HandPlayerView(name, cards, HistoryFormat.cardIds(cards), chipChange,
                    HistoryFormat.signedChips(chipChange), name.equals(hand.getWinnerName())));
        }
        return new HandDetailView(hand.getId(), dateOf(hand.getPlayedAt()), players, hand.getBoardCards(),
                HistoryFormat.cardIds(hand.getBoardCards()), HandLogNarrator.streetsOf(hand),
                hand.getWinnerName(), outcomeOf(hand.getId(), summaries));
    }

    /**
     * Says how a hand ended for the human player, from the line of the list
     * that belongs to the same hand. There is nothing to say about a hand
     * that is not in the list.
     */
    private static String outcomeOf(String id, List<HandSummaryData> summaries) {
        String outcome = NOTHING;
        for (HandSummaryData summary : summaries) {
            if (summary.getId().equals(id)) {
                outcome = outcomeOf(summary);
            }
        }
        return outcome;
    }

    private static String outcomeOf(HandSummaryData summary) {
        int chipChange = summary.getHumanChipChange();
        String outcome = SPLIT_OUTCOME;
        if (HandSummaryView.WON.equals(summary.getResult())) {
            outcome = "You won " + chipsOf(chipChange) + ".";
        }
        else if (HandSummaryView.LOST.equals(summary.getResult())) {
            outcome = "You lost " + chipsOf(-chipChange) + ".";
        }
        return outcome;
    }

    private static String chipsOf(int count) {
        String chips = count + CHIPS;
        if (count == 1) {
            chips = ONE_CHIP;
        }
        return chips;
    }

    /**
     * Writes a time, given as an ISO-8601 instant, as a date and a time of
     * day in this presenter's time zone. A text that is not such a time is
     * shown as it is.
     */
    private String dateOf(String playedAt) {
        String date;
        try {
            date = this.dateFormat.format(Instant.parse(playedAt));
        }
        catch (DateTimeParseException exception) {
            date = playedAt;
        }
        return date;
    }

    private void publish(ViewHistoryState state) {
        this.viewModel.setState(state);
        this.viewModel.firePropertyChanged();
    }
}
