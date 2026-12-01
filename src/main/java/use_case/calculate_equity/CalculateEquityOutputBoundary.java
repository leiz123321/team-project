package use_case.calculate_equity;

/**
 * How the use case "Calculate the chance of winning" reports its result.
 */
public interface CalculateEquityOutputBoundary {

    /**
     * Shows the chances for the cards the user entered.
     *
     * @param outputData the cards and their chances
     */
    void prepareSuccessView(CalculateEquityOutputData outputData);

    /**
     * Reports that the cards the user entered cannot be used, so no chances
     * were worked out.
     *
     * @param errorMessage the reason, as a sentence for the user
     */
    void prepareFailView(String errorMessage);
}
