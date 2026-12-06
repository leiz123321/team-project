package use_case.view_history;

import java.util.List;

/**
 * The output of the use case "Review past hands" when the list is shown: one
 * summary per hand, newest first.
 */
public final class ViewHistoryListOutputData {
    private final List<HandSummary> hands;

    /**
     * Creates the output.
     *
     * @param hands the summaries, newest first
     */
    public ViewHistoryListOutputData(List<HandSummary> hands) {
        this.hands = List.copyOf(hands);
    }

    /**
     * Returns the summaries, newest first, in a list that cannot be changed.
     */
    public List<HandSummary> getHands() {
        return this.hands;
    }
}
