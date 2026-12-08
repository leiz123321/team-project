package use_case.configure_bot;

import java.util.List;

/**
 * Presents the settings and outcomes without exposing credential values or storage exceptions.
 */
public interface ProviderSettingsOutputBoundary {
    void presentProviders(List<String> names, String selected);

    default void presentSavedKeys(String provider, List<String> names, String selected) {
        // Presenters without a saved-key selector only display operation outcomes.
    }

    default void presentHttpTestFailure(String provider, int status) {
        presentResult(provider, ProviderSettingsOutcome.API_TEST_FAILED);
    }

    /**
     * An empty provider name denotes an error loading the whole settings screen.
     */
    void presentResult(String provider, ProviderSettingsOutcome outcome);
}
