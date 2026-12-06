package use_case.configure_bot;

/**
 * Meaning of a completed settings operation, independent of the UI's wording.
 */
public enum ProviderSettingsOutcome {
    SETTINGS_LOAD_FAILED,
    PROVIDER_SELECTED,
    PROVIDER_SESSION_ONLY,
    PROVIDER_SELECTION_FAILED,
    INVALID_KEY,
    SESSION_KEY_SET,
    SESSION_KEY_SET_FAILED,
    KEY_SAVED,
    SESSION_KEY_SET_SAVE_FAILED,
    SESSION_KEY_CLEARED,
    SESSION_KEY_CLEAR_FAILED,
    SAVED_KEY_REMOVED,
    SAVED_KEY_REMOVE_FAILED
}
