package interface_adapter.configure_bot;

import java.util.List;
import java.util.Map;

import use_case.configure_bot.ProviderSettingsOutcome;
import use_case.configure_bot.ProviderSettingsOutputBoundary;

/**
 * Converts settings outcomes into display text without revealing credential values.
 */
public final class ProviderSettingsPresenter implements ProviderSettingsOutputBoundary {
    private static final Map<ProviderSettingsOutcome, String> MESSAGES = Map.ofEntries(
            Map.entry(ProviderSettingsOutcome.SETTINGS_LOAD_FAILED, "Could not load LLM "
                    + "providers."),
            Map.entry(ProviderSettingsOutcome.PROVIDER_SELECTED, "Provider selected."),
            Map.entry(ProviderSettingsOutcome.PROVIDER_SESSION_ONLY, "Provider selected for "
                    + "this session only."),
            Map.entry(ProviderSettingsOutcome.PROVIDER_SELECTION_FAILED, "Could not select "
                    + "this provider."),
            Map.entry(ProviderSettingsOutcome.INVALID_KEY, "Enter an API key."),
            Map.entry(ProviderSettingsOutcome.INVALID_KEY_NAME, "Enter a saved key name of 1 to 64 printable characters."),
            Map.entry(ProviderSettingsOutcome.KEY_LIST_LOAD_FAILED, "Could not load saved key names."),
            Map.entry(ProviderSettingsOutcome.SAVED_KEY_SELECTED, "Saved key selected."),
            Map.entry(ProviderSettingsOutcome.SAVED_KEY_SELECTION_FAILED, "Could not select this saved key."),
            Map.entry(ProviderSettingsOutcome.API_TEST_SUCCEEDED, "API test succeeded."),
            Map.entry(ProviderSettingsOutcome.API_TEST_FAILED, "API test failed."),
            Map.entry(ProviderSettingsOutcome.API_TEST_KEY_MISSING, "API test failed. Set an API key for this provider."),
            Map.entry(ProviderSettingsOutcome.API_TEST_TIMEOUT, "API test timed out. Check the connection and try again."),
            Map.entry(ProviderSettingsOutcome.API_TEST_UNREACHABLE,
                    "API test failed. Check the network connection and service address."),
            Map.entry(ProviderSettingsOutcome.API_TEST_INVALID_REPLY,
                    "API test failed. The provider returned no usable reply."),
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_SET, "Session key set."),
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_SET_FAILED, "Could not set the "
                    + "session key."),
            Map.entry(ProviderSettingsOutcome.KEY_SAVED, "Key saved on this device."),
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_SET_SAVE_FAILED,
                    "Session key set. Could not save it on this device."),
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_CLEARED, "Session key cleared."),
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_CLEAR_FAILED, "Could not clear the"
                    + " session key."),
            Map.entry(ProviderSettingsOutcome.SAVED_KEY_REMOVED,
                    "Saved key removed. Any key entered for this session stays active."),
            Map.entry(ProviderSettingsOutcome.SAVED_KEY_REMOVE_FAILED, "Could not remove the "
                    + "saved key."));

    private final ProviderSettingsViewModel model;

    public ProviderSettingsPresenter(ProviderSettingsViewModel model) {
        this.model = model;
    }

    @Override
    public void presentProviders(List<String> names, String selected) {
        model.showProviders(names, selected, "Keys are session only unless you choose "
                + "to remember them.");
    }

    @Override
    public void presentSavedKeys(String provider, List<String> names, String selected) {
        model.showSavedKeys(provider, names, selected);
    }

    @Override
    public void presentHttpTestFailure(String provider, int status) {
        String reason;
        switch (status) {
            case 401:
            case 403:
                reason = "Check the API key and its permissions.";
                break;
            case 404:
                reason = "Check the model and service address.";
                break;
            case 429:
                reason = "Check the rate limit or quota and try again later.";
                break;
            default:
                reason = status >= 500 ? "Try the service again later." : "Check the provider settings.";
                break;
        }
        model.showMessage(provider, "API test failed (HTTP " + status + "). " + reason);
    }

    @Override
    public void presentResult(String provider, ProviderSettingsOutcome outcome) {
        // A failed selection describes the requested provider while the previous one stays visible.
        String target = outcome == ProviderSettingsOutcome
                .PROVIDER_SELECTION_FAILED ? "" : provider;
        model.showMessage(target, MESSAGES.get(outcome));
    }
}
