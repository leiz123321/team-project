package data_access.llm;

import java.util.Locale;

import com.github.javakeyring.Keyring;
import com.github.javakeyring.KeyringStorageType;
import com.github.javakeyring.PasswordAccessException;

/** Adapts java-keyring's platform-specific missing-item responses to an empty credential. */
final class NativeApiKeyVault implements SystemApiKeyStore.Vault {
    private static final String SERVICE = "io.github.leiz123321.team-project.poker";

    @Override
    public char[] read(String account) throws Exception {
        try (Keyring ring = open()) {
            try {
                return ring.getPassword(SERVICE, account).toCharArray();
            } catch (PasswordAccessException failure) {
                if (!missingItem(account, failure)) {
                    throw failure;
                }
                return new char[0];
            }
        }
    }

    @Override
    public void write(String account, char[] key) throws Exception {
        Keyring ring = open();
        try {
            ring.setPassword(SERVICE, account, new String(key));
        } finally {
            // A close failure after a completed native write must not roll back its opt-in marker.
            try {
                ring.close();
            } catch (Exception ignored) {
                // The backend has already reported the result of the write.
            }
        }
    }

    @Override
    public void remove(String account) throws Exception {
        try (Keyring ring = open()) {
            try {
                ring.deletePassword(SERVICE, account);
            } catch (PasswordAccessException failure) {
                if (!missingItem(account, failure)) {
                    throw failure;
                }
            }
        }
    }

    // A denied macOS read during deletion has a similar prefix and must preserve the marker.
    private static boolean missingItem(String account, PasswordAccessException failure) {
        String missing = "No stored credentials match " + SERVICE + " account: " + account;
        return missing.equals(failure.getMessage())
                || ("No password to delete. " + missing).equals(failure.getMessage())
                || "Error code 1168".equals(failure.getMessage());
    }

    private static Keyring open() throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.startsWith("mac")) {
            return Keyring.create(KeyringStorageType.OSX_KEYCHAIN);
        }
        if (os.startsWith("windows")) {
            return Keyring.create(KeyringStorageType.WINDOWS_CREDENTIAL_STORE);
        }
        if (os.startsWith("linux")) {
            return Keyring.create(KeyringStorageType.GNOME_KEYRING);
        }
        throw new IllegalStateException("Unsupported operating system.");
    }
}
