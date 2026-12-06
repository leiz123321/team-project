package use_case.view_history;

import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import entity.HandRecord;

/**
 * Runs the use case "Review past hands": lists the hands already played,
 * newest first, and shows the details of the one the user selects. Every
 * result is described from the human player's point of view.
 */
public class ViewHistoryInteractor implements ViewHistoryInputBoundary {
    static final String NO_HANDS =
            "No hands have been played yet. Play a hand and it will appear here.";
    static final String NOT_FOUND = "That hand is not in the history any more.";
    static final String UNREADABLE = "The hand history could not be read.";

    private final ViewHistoryDataAccessInterface history;
    private final ViewHistoryOutputBoundary outputBoundary;
    private final String humanName;

    /**
     * Creates the interactor.
     *
     * @param history where the finished hands are read from
     * @param outputBoundary where the result is reported
     * @param humanName the name the human player has in every hand record
     * @throws IllegalArgumentException if an argument is null
     */
    public ViewHistoryInteractor(ViewHistoryDataAccessInterface history,
            ViewHistoryOutputBoundary outputBoundary,
                                 String humanName) {
        if (history == null || outputBoundary == null || humanName == null) {
            throw new IllegalArgumentException(
                    "history, outputBoundary, and humanName must not be null");
        }
        this.history = history;
        this.outputBoundary = outputBoundary;
        this.humanName = humanName;
    }

    @Override
    public void showList() {
        List<HandRecord> records = load();
        if (records == null) {
            return;
        }
        if (records.isEmpty()) {
            this.outputBoundary.prepareEmptyView(NO_HANDS);
            return;
        }
        List<HandRecord> newestFirst = new ArrayList<>(records);
        newestFirst.sort(Comparator.comparing(HandRecord::getPlayedAt).reversed());
        List<HandSummary> summaries = new ArrayList<>();
        for (HandRecord record : newestFirst) {
            summaries.add(summarize(record));
        }
        this.outputBoundary.prepareListView(new ViewHistoryListOutputData(summaries));
    }

    @Override
    public void showHand(ViewHistoryInputData inputData) {
        List<HandRecord> records = load();
        if (records == null) {
            return;
        }
        for (HandRecord record : records) {
            if (record.getId().equals(inputData.getHandId())) {
                this.outputBoundary.prepareHandView(describe(record));
                return;
            }
        }
        this.outputBoundary.prepareFailView(NOT_FOUND);
    }

    /**
     * Reads the history, reporting a failure to the user.
     *
     * @return the records, or null if they could not be read
     */
    private List<HandRecord> load() {
        try {
            return this.history.loadAll();
        }
        catch (UncheckedIOException exception) {
            this.outputBoundary.prepareFailView(UNREADABLE);
            return null;
        }
    }

    private HandSummary summarize(HandRecord record) {
        int human = record.getPlayerNames().indexOf(this.humanName);
        int chipChange = 0;
        if (human >= 0) {
            chipChange = record.getChipChanges().get(human);
        }
        HandResult result;
        if (record.getWinnerName() == null) {
            result = HandResult.SPLIT;
        }
        else if (record.getWinnerName().equals(this.humanName)) {
            result = HandResult.WON;
        }
        else {
            result = HandResult.LOST;
        }
        return new HandSummary(record.getId(), record.getPlayedAt(), result, chipChange);
    }

    private ViewHistoryHandOutputData describe(HandRecord record) {
        List<String> names = record.getPlayerNames();
        int human = names.indexOf(this.humanName);
        String humanCards = "";
        String opponentName = "";
        String opponentCards = "";
        for (int i = 0; i < names.size(); i++) {
            if (i == human) {
                humanCards = record.getHoleCards().get(i);
            }
            else {
                opponentName = names.get(i);
                opponentCards = record.getHoleCards().get(i);
            }
        }
        return new ViewHistoryHandOutputData(summarize(record), humanCards, opponentName,
                opponentCards,
                record.getBoardCards(), record.getActions(), record.getWinnerName());
    }
}
