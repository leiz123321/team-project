package use_case.view_history;

import java.util.List;

/**
 * The output of the use case "Review past hands": a summary of every hand
 * played and, if a hand was selected, that hand in full.
 */
public final class ViewHistoryOutputData {
    private final List<HandSummaryData> hands;
    private final HandDetailData selectedHand;

    /**
     * Creates the output.
     *
     * @param hands a summary of every hand played, newest first
     * @param selectedHand the selected hand in full, or null if no hand was
     *        selected
     * @throws IllegalArgumentException if hands is null
     * @throws NullPointerException if hands contains null
     */
    public ViewHistoryOutputData(List<HandSummaryData> hands, HandDetailData selectedHand) {
        if (hands == null) {
            throw new IllegalArgumentException("hands must not be null");
        }
        this.hands = List.copyOf(hands);
        this.selectedHand = selectedHand;
    }

    /**
     * Returns a summary of every hand played, newest first, as a list that
     * cannot be changed.
     */
    public List<HandSummaryData> getHands() {
        return this.hands;
    }

    /**
     * Returns whether a hand was selected, so that its details are present.
     */
    public boolean hasSelectedHand() {
        return this.selectedHand != null;
    }

    /**
     * Returns the selected hand in full, or null if no hand was selected.
     */
    public HandDetailData getSelectedHand() {
        return this.selectedHand;
    }
}
