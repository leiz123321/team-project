package interface_adapter.view_history;

import java.util.List;

/**
 * Everything the history screen shows, at one moment: the list of past
 * hands, the hand that is selected, and what became of the last request.
 *
 * <p>A state cannot be changed; the presenter publishes a new one every time
 * the use case answers.
 */
public final class ViewHistoryState {
    private static final String NOTHING = "";

    private final List<HandSummaryView> hands;
    private final HandDetailView selectedHand;
    private final String errorMessage;

    /**
     * Creates the state of a history screen for which nothing has been loaded
     * yet: no hands, no selected hand, and no error message.
     */
    public ViewHistoryState() {
        this(List.of(), null, NOTHING);
    }

    /**
     * Creates a state.
     *
     * @param hands one line per past hand, newest first
     * @param selectedHand the selected hand in full, or null if no hand is
     *        selected
     * @param errorMessage why the last request failed, or an empty text if it
     *        did not
     * @throws IllegalArgumentException if hands or errorMessage is null
     * @throws NullPointerException if hands contains null
     */
    public ViewHistoryState(List<HandSummaryView> hands, HandDetailView selectedHand, String errorMessage) {
        if (hands == null || errorMessage == null) {
            throw new IllegalArgumentException("hands and errorMessage must not be null");
        }
        this.hands = List.copyOf(hands);
        this.selectedHand = selectedHand;
        this.errorMessage = errorMessage;
    }

    /**
     * Returns one line per past hand, newest first, as a list that cannot be
     * changed. It is empty if no hands have been played or none have been
     * loaded yet.
     */
    public List<HandSummaryView> getHands() {
        return this.hands;
    }

    /**
     * Returns how many past hands there are.
     */
    public int getHandCount() {
        return this.hands.size();
    }

    /**
     * Returns whether a hand is selected, so that its details are present.
     */
    public boolean hasSelectedHand() {
        return this.selectedHand != null;
    }

    /**
     * Returns the selected hand in full, or null if no hand is selected.
     */
    public HandDetailView getSelectedHand() {
        return this.selectedHand;
    }

    /**
     * Returns the id of the selected hand, which is the id of one of the
     * lines of {@link #getHands()}, or an empty text if no hand is selected.
     */
    public String getSelectedId() {
        String id = NOTHING;
        if (this.selectedHand != null) {
            id = this.selectedHand.getId();
        }
        return id;
    }

    /**
     * Returns why the last request failed, as a sentence for the user, or an
     * empty text if it did not fail. When no hands have been played yet, this
     * is the sentence that says so.
     */
    public String getErrorMessage() {
        return this.errorMessage;
    }
}
