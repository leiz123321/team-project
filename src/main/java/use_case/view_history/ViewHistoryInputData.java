package use_case.view_history;

/**
 * The input of the use case "Review past hands" when the user selects a hand:
 * the identifier of that hand.
 */
public final class ViewHistoryInputData {
    private final String handId;

    /**
     * Creates the input.
     *
     * @param handId the identifier of the selected hand
     */
    public ViewHistoryInputData(String handId) {
        this.handId = handId;
    }

    public String getHandId() {
        return this.handId;
    }
}
