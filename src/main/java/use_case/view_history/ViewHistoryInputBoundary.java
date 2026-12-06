package use_case.view_history;

/**
 * What a controller calls to run the use case "Review past hands".
 */
public interface ViewHistoryInputBoundary {

    /**
     * Lists every hand played so far, newest first. If there are none, or the
     * history cannot be read, the output boundary is told why instead.
     */
    void showList();

    /**
     * Shows everything about one hand: the cards, every action in order, and
     * the outcome.
     *
     * @param inputData which hand to show
     */
    void showHand(ViewHistoryInputData inputData);
}
