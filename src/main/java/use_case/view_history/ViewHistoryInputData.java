package use_case.view_history;

/**
 * The input of the use case "Review past hands": which hand, if any, the user
 * selected.
 */
public final class ViewHistoryInputData {
    private final String selectedId;

    /**
     * Creates the input.
     *
     * @param selectedId the identifier of the hand whose details are wanted;
     *        null or blank to only list the hands. Null is treated as an
     *        empty text
     */
    public ViewHistoryInputData(String selectedId) {
        if (selectedId == null) {
            this.selectedId = "";
        }
        else {
            this.selectedId = selectedId;
        }
    }

    /**
     * Returns the identifier of the selected hand. It is never null; it is
     * blank when no hand is selected.
     */
    public String getSelectedId() {
        return this.selectedId;
    }
}
