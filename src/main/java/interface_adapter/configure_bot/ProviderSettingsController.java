package interface_adapter.configure_bot;

import use_case.configure_bot.ProviderSettingsInputBoundary;

/**
 * Forwards the player's provider and credential choices to the settings use case.
 */
public final class ProviderSettingsController {
    private final ProviderSettingsInputBoundary settings;

    public ProviderSettingsController(ProviderSettingsInputBoundary settings) {
        this.settings = settings;
    }

    public void load() {
        settings.load();
    }

    public void selectProvider(String provider) {
        settings.selectProvider(provider);
    }

    public void useKey(String provider, char[] key, boolean remember) {
        settings.useKey(provider, key, remember);
    }

    public void useKey(String provider, String keyName, char[] key, boolean remember) {
        settings.useKey(provider, keyName, key, remember);
    }

    public void selectSavedKey(String provider, String keyName) {
        settings.selectSavedKey(provider, keyName);
    }

    public void testApi(String provider) {
        settings.testApi(provider);
    }

    public void clearSessionKey(String provider) {
        settings.clearSessionKey(provider);
    }

    public void forgetSavedKey(String provider, String keyName) {
        settings.forgetSavedKey(provider, keyName);
    }

    public void forgetSavedKey(String provider) {
        settings.forgetSavedKey(provider);
    }
}
