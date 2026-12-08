package use_case.configure_bot;

import java.util.List;

import use_case.opponent_action.OpponentUnavailableException;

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

    default List<String> savedKeyNames(String provider) {
        return List.of();
    }

    /** The selected saved label, or an empty string when none is selected. */
    default String selectedKeyName(String provider) {
        return "";
    }

    default void rememberApiKey(String provider, String keyName, char[] key) {
        throw new UnsupportedOperationException("Named credentials are unavailable.");
    }

    default void selectSavedKey(String provider, String keyName) {
        throw new UnsupportedOperationException("Named credentials are unavailable.");
    }

    default void forgetApiKey(String provider, String keyName) {
        throw new UnsupportedOperationException("Named credentials are unavailable.");
    }

    /** Tests the same credentials used for play. Failures must omit credential and response data. */
    default void testApi(String provider) throws OpponentUnavailableException {
        throw new OpponentUnavailableException("This provider does not support API testing.");
    }
}
