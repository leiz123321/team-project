package use_case.configure_bot;

/**
 * The output boundary for the Configure Bot Use Case.
 */
public interface ConfigureBotOutputBoundary {

    /**
     * Shows the stored profile when the settings screen opens.
     */
    default void prepareLoadedView(ConfigureBotOutputData outputData) {
        prepareSuccessView(outputData);
    }

    /**
     * Reports that the stored settings could not be read.
     */
    default void prepareLoadFailView(String errorMessage) {
        prepareFailView(errorMessage);
    }

    /**
     * Prepares the success view for the Configure Bot Use Case.
     *
     * @param outputData the output data
     */
    void prepareSuccessView(ConfigureBotOutputData outputData);

    /**
     * Prepares the failure view for the Configure Bot Use Case.
     *
     * @param errorMessage the explanation of the failure
     */
    void prepareFailView(String errorMessage);
}

