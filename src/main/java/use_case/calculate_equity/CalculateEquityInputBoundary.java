package use_case.calculate_equity;

/**
 * What a controller calls to run the use case "Calculate the chance of
 * winning".
 */
public interface CalculateEquityInputBoundary {

    /**
     * Works out the chances of winning, tying, and losing for the cards the
     * user entered. The result, or the reason the cards cannot be used, is
     * reported through the output boundary.
     *
     * @param inputData the user's hole cards and community cards, as text
     */
    void execute(CalculateEquityInputData inputData);
}
