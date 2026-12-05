package use_case.configure_bot;

/**
 * Provider and credential commands available from the opponent settings screen.
 */
public interface ProviderSettingsInputBoundary {
    void load();

    void selectProvider(String name);

    /**
     * The caller owns the key array and may clear it when this command returns.
     */
    void useKey(String name, char[] key, boolean remember);

    void clearSessionKey(String name);

    void forgetSavedKey(String name);
}
