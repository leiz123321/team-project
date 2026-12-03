package interface_adapter.view_history;

import use_case.view_history.ViewHistoryInputBoundary;
import use_case.view_history.ViewHistoryInputData;

/**
 * Passes what the user does on the hand history screen to the use case
 * "Review past hands".
 */
public class ViewHistoryController {
    private final ViewHistoryInputBoundary interactor;

    /**
     * Creates the controller.
     *
     * @param interactor the use case to run
     * @throws IllegalArgumentException if interactor is null
     */
    public ViewHistoryController(ViewHistoryInputBoundary interactor) {
        if (interactor == null) {
            throw new IllegalArgumentException("interactor must not be null");
        }
        this.interactor = interactor;
    }

    /**
     * Asks for the list of hands played so far. The result arrives through
     * the hand history view model.
     */
    public void showList() {
        this.interactor.showList();
    }

    /**
     * Asks for the details of the hand the user selected.
     *
     * @param handId the identifier of the selected hand
     */
    public void showHand(String handId) {
        this.interactor.showHand(new ViewHistoryInputData(handId));
    }
}
