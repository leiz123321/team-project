package interface_adapter.view_history;

import use_case.view_history.ViewHistoryInputBoundary;
import use_case.view_history.ViewHistoryInputData;

/**
 * Passes what the user does on the history screen to the use case "Review
 * past hands". The result arrives through the {@link ViewHistoryViewModel}.
 */
public class ViewHistoryController {
    private static final String NO_SELECTION = "";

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
     * Asks for the list of past hands without the details of any of them, to
     * show when the history screen opens.
     */
    public void execute() {
        execute(NO_SELECTION);
    }

    /**
     * Asks for the list of past hands together with the details of one hand.
     *
     * @param selectedId the id of the hand the user selected, as given by
     *        {@link HandSummaryView#getId()}; null or blank for no hand
     */
    public void execute(String selectedId) {
        this.interactor.execute(new ViewHistoryInputData(selectedId));
    }
}
