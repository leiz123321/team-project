package data_access.llm;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;

import com.github.javakeyring.Keyring;
import com.github.javakeyring.KeyringStorageType;
import com.github.javakeyring.PasswordAccessException;

/**
 * Stores the key in the current OS user's credential manager.
 * Only an empty opt-in marker goes on disk.
 */
final class SystemApiKeyStore implements SavedApiKeyStore {
    private static final String SERVICE = "io.github.leiz123321.team-project.poker";
    private static final Object LOCK = new Object();
    private final String account;
    private final Path marker;

    SystemApiKeyStore() {
        this(LlmProviders.anthropic());
    }

    SystemApiKeyStore(LlmProvider provider) {
        this(provider, Path.of(System.getProperty("user.home"), ".team-project-poker"));
    }

    SystemApiKeyStore(LlmProvider provider, Path directory) {
        this.account = provider.id() + "-api-key";
        this.marker = directory.resolve(provider.keyMarkerName()).toAbsolutePath();
    }

    SystemApiKeyStore(Path marker) {
        this.account = LlmProviders.anthropic().id() + "-api-key";
        this.marker = marker.toAbsolutePath();
    }

    @Override
    public char[] load() {
        return access(false, new char[0], (ring, remembered) -> {
            try {
                return ring.getPassword(SERVICE, account).toCharArray();
            } catch (PasswordAccessException failure) {
                if (!missingItem(failure)) {
                    throw failure;
                }
                Files.deleteIfExists(marker);
                return new char[0];
            }
        });
    }

    @Override
    public void save(char[] key) {
        if (key == null || key.length == 0) {
            throw new IllegalStateException("An empty API key cannot be stored.");
        }
        access(true, null, (ring, remembered) -> {
            if (!remembered) {
                // Establish opt-in first so a process exit cannot leave a saved key
                // without its marker.
                Files.createFile(marker);
            }
            try {
                ring.setPassword(SERVICE, account, new String(key));
            } catch (Exception | LinkageError failure) {
                if (!remembered) {
                    Files.deleteIfExists(marker);
                }
                throw failure;
            }
            return null;
        });
    }

    @Override
    public void delete() {
        access(false, null, (ring, remembered) -> {
            try {
                ring.deletePassword(SERVICE, account);
            } catch (PasswordAccessException failure) {
                if (!missingItem(failure)) {
                    throw failure;
                }
            }
            Files.deleteIfExists(marker);
            return null;
        });
    }

    // java-keyring 1.0.4 propagates missing-item status as text. In particular, a denied macOS
    // read during deletion has a similar prefix and must not clear the opt-in marker.
    private boolean missingItem(PasswordAccessException failure) {
        String missing = "No stored credentials match " + SERVICE + " account: " + account;
        return missing.equals(failure.getMessage())
                || ("No password to delete. " + missing).equals(failure.getMessage())
                || "Error code 1168".equals(failure.getMessage());
    }

    private boolean remembersKey() throws IOException {
        try {
            if (!Files.readAttributes(marker, BasicFileAttributes.class).isRegularFile()) {
                throw new IOException("Invalid credential marker.");
            }
            return true;
        } catch (NoSuchFileException absent) {
            return false;
        }
    }

    private <T> T access(boolean saving, T absent, KeyringAction<T> action) {
        synchronized (LOCK) {
            try {
                if (!saving && !remembersKey()) {
                    return absent;
                }
                // Serialize the native change and the marker update across game instances.
                Files.createDirectories(marker.getParent());
                Path lockFile = marker.resolveSibling(marker.getFileName() + ".lock");
                try (FileChannel file = FileChannel.open(lockFile, StandardOpenOption.CREATE,
                        StandardOpenOption.WRITE);
                     FileLock lock = file.lock()) {
                    boolean remembered = remembersKey();
                    if (!saving && !remembered) {
                        return absent;
                    }
                    try (Keyring ring = openKeyring()) {
                        return action.run(ring, remembered);
                    }
                }
            } catch (Exception | LinkageError failure) {
                // Native error messages and causes can quote values supplied to the store.
                throw new IllegalStateException("The system credential store could not "
                        + "complete the operation.");
            }
        }
    }

    private static Keyring openKeyring() throws Exception {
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

    @FunctionalInterface
    private interface KeyringAction<T> {
        T run(Keyring ring, boolean remembered) throws Exception;
    }
}
