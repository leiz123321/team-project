package use_case.view_history;

import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import entity.HandRecord;

/**
 * Runs the use case "Review past hands": lists every hand in the history,
 * newest first, and gives the details of the hand the user selected.
 *
 * <p>Each hand is summed up from the human player's side. The human is the
 * player named {@link #HUMAN_NAME}; in a record without that name, the first
 * player is taken to be the human.
 */
public class ViewHistoryInteractor implements ViewHistoryInputBoundary {

    /** The name the human player has in the records. */
    public static final String HUMAN_NAME = "You";

    private static final String NO_HANDS_MESSAGE = "No hands have been played yet.";
    private static final String UNREADABLE_HISTORY = "The hand history could not be read.";
    private static final String UNKNOWN_HAND_MESSAGE = "That hand is not in the history.";
    private static final String NO_WINNER = "";
    private static final String CARD_SEPARATOR = "\\s+";

    private final ViewHistoryDataAccessInterface dataAccess;
    private final ViewHistoryOutputBoundary presenter;

    /**
     * Creates the interactor.
     *
     * @param dataAccess where the records of past hands are found
     * @param presenter where the result is reported
     * @throws IllegalArgumentException if an argument is null
     */
    public ViewHistoryInteractor(ViewHistoryDataAccessInterface dataAccess,
                                 ViewHistoryOutputBoundary presenter) {
        if (dataAccess == null || presenter == null) {
            throw new IllegalArgumentException("dataAccess and presenter must not be null");
        }
        this.dataAccess = dataAccess;
        this.presenter = presenter;
    }

    @Override
    public void execute(ViewHistoryInputData inputData) {
        List<HandRecord> records;
        try {
            records = this.dataAccess.loadAll();
        }
        catch (UncheckedIOException exception) {
            this.presenter.prepareFailView(UNREADABLE_HISTORY);
            return;
        }
        if (records.isEmpty()) {
            this.presenter.prepareFailView(NO_HANDS_MESSAGE);
            return;
        }
        String selectedId = inputData.getSelectedId().trim();
        HandDetailData selectedHand = null;
        if (!selectedId.isEmpty()) {
            HandRecord selected = find(records, selectedId);
            if (selected == null) {
                this.presenter.prepareFailView(UNKNOWN_HAND_MESSAGE);
                return;
            }
            selectedHand = detailOf(selected);
        }
        List<HandSummaryData> hands = new ArrayList<>();
        for (int i = records.size() - 1; i >= 0; i--) {
            hands.add(summaryOf(records.get(i)));
        }
        this.presenter.prepareSuccessView(new ViewHistoryOutputData(hands, selectedHand));
    }

    private static HandRecord find(List<HandRecord> records, String id) {
        HandRecord found = null;
        for (HandRecord record : records) {
            if (record.getId().equals(id)) {
                found = record;
            }
        }
        return found;
    }

    private static HandSummaryData summaryOf(HandRecord record) {
        int human = humanIndexOf(record);
        String winnerName = record.getWinnerName();
        String result;
        if (winnerName == null) {
            result = HandSummaryData.RESULT_SPLIT;
        }
        else if (winnerName.equals(record.getPlayerNames().get(human))) {
            result = HandSummaryData.RESULT_WON;
        }
        else {
            result = HandSummaryData.RESULT_LOST;
        }
        return new HandSummaryData(record.getId(), record.getPlayedAt().toString(),
                record.getChipChanges().get(human), result,
                cardsOf(record.getHoleCards().get(human)), record.getBoardCards());
    }

    private static HandDetailData detailOf(HandRecord record) {
        List<List<String>> holeCards = new ArrayList<>();
        for (String cards : record.getHoleCards()) {
            holeCards.add(cardsOf(cards));
        }
        String winnerName = record.getWinnerName();
        if (winnerName == null) {
            winnerName = NO_WINNER;
        }
        return new HandDetailData(record.getId(), record.getPlayedAt().toString(), record.getPlayerNames(),
                holeCards, record.getBoardCards(), record.getActions(), winnerName, record.getChipChanges());
    }

    /**
     * Returns the place of the human player in the record's lists about
     * players: the player named {@link #HUMAN_NAME}, or the first player if
     * nobody has that name.
     */
    private static int humanIndexOf(HandRecord record) {
        return Math.max(record.getPlayerNames().indexOf(HUMAN_NAME), 0);
    }

    /**
     * Splits one player's hole cards, which a record keeps as a single text
     * such as "A♠ K♥", into one text per card.
     */
    private static List<String> cardsOf(String holeCards) {
        List<String> cards = new ArrayList<>();
        for (String card : holeCards.trim().split(CARD_SEPARATOR)) {
            if (!card.isEmpty()) {
                cards.add(card);
            }
        }
        return cards;
    }
}
