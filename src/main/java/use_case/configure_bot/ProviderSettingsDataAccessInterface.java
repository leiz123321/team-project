package use_case.configure_bot;

import java.util.List;

/**
 * Access to the active opponent, its remembered selection, and each provider's credentials.
 */
public interface ProviderSettingsDataAccessInterface {
    List<String> providerNames();

    String selectedProvider();

    void selectProvider(String name);

    void saveSelectedProvider(String name);

    /**
     * Returns false for an unusable key. Implementations must copy any key they retain.
     */
    boolean setSessionApiKey(String name, char[] key);

    void clearSessionApiKey(String name);

    /**
     * Uses the caller-owned key only for the duration of this operation.
     */
    void rememberApiKey(String name, char[] key);

    void forgetApiKey(String name);
}
