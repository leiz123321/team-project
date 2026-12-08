package use_case.opponent_action;

/**
 * Starts the computer opponent's next betting action.
 */
public interface OpponentActionInputBoundary {

    /** Whether the opponent is configured to ask an outside source for its next decision. */
    default boolean isConfigured() {
        return true;
    }

    /**
     * Lets the computer opponent decide and take its action in the hand in
     * progress. The result is reported through the output boundary. Deciding
     * may take noticeable time.
     */
    void execute();
}
