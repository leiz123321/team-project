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
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_SET, "Session key set."),
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_SET_FAILED, "Could not set the "
                    + "session key."),
            Map.entry(ProviderSettingsOutcome.KEY_SAVED, "Key saved on this device."),
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_SET_SAVE_FAILED,
                    "Session key set. Could not save it on this device."),
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_CLEARED, "Session key cleared."),
            Map.entry(ProviderSettingsOutcome.SESSION_KEY_CLEAR_FAILED, "Could not clear the"
                    + "session key."),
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
    public void presentResult(String provider, ProviderSettingsOutcome outcome) {
        // A failed selection describes the requested provider while the previous one stays visible.
        String target = outcome == ProviderSettingsOutcome
                .PROVIDER_SELECTION_FAILED ? "" : provider;
        model.showMessage(target, MESSAGES.get(outcome));
    }
}
