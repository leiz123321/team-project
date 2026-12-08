package data_access.llm;

import java.util.Arrays;
import java.util.List;

import use_case.configure_bot.SavedKeyName;

/** Optional, provider-specific persistent credentials. Failures must not disclose a key. */
interface SavedApiKeyStore {
    String DEFAULT_NAME = "Default";

    /** Returns a caller-owned key, or an empty array when there is no saved key. */
    char[] load();

    /** Reads exactly this profile, without switching profiles or substituting a fallback. */
    default char[] load(String name) {
        if (!profileName(name).equals(selectedName())) {
            throw new IllegalArgumentException("Choose an existing saved key.");
        }
        return load();
    }

    /** Saves under the current name (Default if empty). The caller owns the input. */
    void save(char[] key);

    /** Removes the active credential if present. */
    void delete();

    // Single-credential implementations can continue to expose their original slot as Default.
    default List<String> names() {
        char[] key = load();
        try {
            return key.length == 0 ? List.of() : List.of(DEFAULT_NAME);
        } finally {
            Arrays.fill(key, '\0');
        }
    }

    /** Returns the active name, or an empty string when nothing is saved. */
    default String selectedName() {
        return names().isEmpty() ? "" : DEFAULT_NAME;
    }

    default void save(String name, char[] key) {
        if (!DEFAULT_NAME.equals(profileName(name))) {
            throw new IllegalStateException("This store supports only the Default profile.");
        }
        save(key);
    }

    default void select(String name) {
        if (!names().contains(profileName(name))) {
            throw new IllegalArgumentException("Choose an existing saved key.");
        }
    }

    default void delete(String name) {
        if (DEFAULT_NAME.equals(profileName(name))) {
            delete();
        }
    }

    static String profileName(String name) {
        return SavedKeyName.normalize(name);
    }
}
