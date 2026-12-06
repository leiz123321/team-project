package use_case.configure_bot;

/**
 * The input boundary for the Configure Bot Use Case.
 */
@FunctionalInterface
public interface ConfigureBotInputBoundary {

    /**
     * Shows the currently stored settings.
     */
    default void load() {
        throw new UnsupportedOperationException("This settings input "
                + "boundary only supports saving.");
    }

    /**
     * Execute the Configure Bot Use Case.
     *
     * @param inputData the input data for this use case
     */
    void execute(ConfigureBotInputData inputData);

}

