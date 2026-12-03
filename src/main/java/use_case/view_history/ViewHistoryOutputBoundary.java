package use_case.view_history;

/**
 * How the use case "Review past hands" reports its result.
 */
public interface ViewHistoryOutputBoundary {

    /**
     * Shows the list of hands played so far.
     *
     * @param outputData one summary per hand, newest first
     */
    void prepareListView(ViewHistoryListOutputData outputData);

    /**
     * Shows everything about the selected hand.
     *
     * @param outputData the details of the hand
     */
    void prepareHandView(ViewHistoryHandOutputData outputData);

    /**
     * Reports that no hand has been played yet, so the list is empty.
     *
     * @param message what to tell the user, as a sentence
     */
    void prepareEmptyView(String message);

    /**
     * Reports that the request could not be carried out: the selected hand is
     * not in the history, or the history cannot be read.
     *
     * @param message the reason, as a sentence for the user
     */
    void prepareFailView(String message);
}
