package use_case.view_history;

/**
 * What a controller calls to run the use case "Review past hands".
 */
public interface ViewHistoryInputBoundary {

    /**
     * Lists the hands that have been played and, if one is selected, gives
     * its details. The result is reported through the output boundary.
     *
     * @param inputData which hand, if any, is selected
     */
    void execute(ViewHistoryInputData inputData);
}
