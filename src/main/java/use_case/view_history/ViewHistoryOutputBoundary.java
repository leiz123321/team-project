package use_case.view_history;

/**
 * How the use case "Review past hands" reports its result.
 */
public interface ViewHistoryOutputBoundary {

    /**
     * Shows the list of past hands and, if one was selected, its details.
     *
     * @param outputData the hands, newest first, and the selected hand
     */
    void prepareSuccessView(ViewHistoryOutputData outputData);

    /**
     * Reports that the history could not be shown as asked: no hands have
     * been played yet, or the selected hand does not exist.
     *
     * @param errorMessage the reason, as a sentence for the user
     */
    void prepareFailView(String errorMessage);
}
