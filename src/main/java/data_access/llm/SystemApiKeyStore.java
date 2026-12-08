package data_access.llm;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/** Stores keys in the user's native keyring. The marker contains only profile names. */
final class SystemApiKeyStore implements SavedApiKeyStore {
    private static final Object LOCK = new Object();
    private final String baseAccount;
    private final Path marker;
    private final Vault vault;

    SystemApiKeyStore() {
        this(LlmProviders.anthropic());
    }

    SystemApiKeyStore(LlmProvider provider) {
        this(provider, Path.of(System.getProperty("user.home"), ".team-project-poker"));
    }

    SystemApiKeyStore(LlmProvider provider, Path directory) {
        this(provider, directory.resolve(provider.keyMarkerName()), new NativeApiKeyVault());
    }

    SystemApiKeyStore(Path marker) {
        this(LlmProviders.anthropic(), marker, new NativeApiKeyVault());
    }

    SystemApiKeyStore(LlmProvider provider, Path marker, Vault vault) {
        this.baseAccount = provider.id() + "-api-key";
        this.marker = marker.toAbsolutePath();
        this.vault = vault;
    }

    @Override
    public List<String> names() {
        return metadata().names;
    }

    @Override
    public String selectedName() {
        return metadata().selected;
    }

    private KeyProfileIndex metadata() {
        try {
            return KeyProfileIndex.read(marker);
        } catch (IOException | RuntimeException failure) {
            throw storeFailure();
        }
    }

    @Override
    public char[] load() {
        return access(false, index -> {
            while (!index.names.isEmpty()) {
                char[] result = vault.read(account(index.selected));
                if (result.length != 0) {
                    return result;
                }
                // The user can also remove an item directly from their OS credential manager.
                index = index.remove(index.selected);
                index.write(marker);
            }
            return new char[0];
        });
    }

    @Override
    public char[] load(String name) {
        String requested = SavedApiKeyStore.profileName(name);
        return access(false, index -> index.names.contains(requested)
                ? vault.read(account(requested)) : new char[0]);
    }

    @Override
    public void save(char[] key) {
        saveKey(null, key);
    }

    @Override
    public void save(String name, char[] key) {
        saveKey(SavedApiKeyStore.profileName(name), key);
    }

    private void saveKey(String requestedName, char[] key) {
        if (key == null || key.length == 0) {
            throw new IllegalStateException("An empty API key cannot be stored.");
        }
        access(true, index -> {
            String name = requestedName;
            if (name == null) {
                name = index.selected.isEmpty() ? DEFAULT_NAME : index.selected;
            }
            String account = account(name);
            // Record the account before writing its secret so a crash cannot strand a native key.
            boolean changeSelection = !name.equals(index.selected);
            if (changeSelection) {
                index.activate(name).write(marker);
            }
            try {
                vault.write(account, key);
            } catch (Exception | LinkageError failure) {
                if (changeSelection) {
                    index.write(marker);
                }
                throw failure;
            }
            return null;
        });
    }

    @Override
    public void select(String name) {
        String selected = SavedApiKeyStore.profileName(name);
        boolean found = access(false, index -> {
            if (!index.names.contains(selected)) {
                return false;
            }
            if (!selected.equals(index.selected)) {
                index.activate(selected).write(marker);
            }
            return true;
        });
        if (!found) {
            throw new IllegalArgumentException("Choose an existing saved key.");
        }
    }

    @Override
    public void delete() {
        deleteKey(null);
    }

    @Override
    public void delete(String name) {
        deleteKey(SavedApiKeyStore.profileName(name));
    }

    private void deleteKey(String requestedName) {
        access(false, index -> {
            String name = requestedName == null ? index.selected : requestedName;
            if (index.names.contains(name)) {
                vault.remove(account(name));
                index.remove(name).write(marker);
            }
            return null;
        });
    }

    private String account(String name) throws NoSuchAlgorithmException {
        if (DEFAULT_NAME.equals(name)) {
            return baseAccount;
        }
        // ASCII, case-insensitive-safe account IDs also work with the Windows ANSI backend.
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(name.getBytes(StandardCharsets.UTF_8));
        return baseAccount + "-" + new BigInteger(1, digest).toString(16);
    }

    private <T> T access(boolean saving, IndexAction<T> action) {
        synchronized (LOCK) {
            try {
                KeyProfileIndex index = KeyProfileIndex.read(marker);
                if (!saving && index.names.isEmpty()) {
                    return action.run(index);
                }
                Path directory = Files.createDirectories(marker.getParent());
                if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("Invalid credential directory.");
                }
                Path lockFile = marker.resolveSibling(marker.getFileName() + ".lock");
                if (Files.exists(lockFile, LinkOption.NOFOLLOW_LINKS)
                        && !Files.isRegularFile(lockFile, LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("Invalid credential lock.");
                }
                try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE,
                        StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                     FileLock ignored = channel.lock()) {
                    return action.run(KeyProfileIndex.read(marker));
                }
            } catch (Exception | LinkageError failure) {
                throw storeFailure();
            }
        }
    }

    private static IllegalStateException storeFailure() {
        // Native exceptions and causes can contain the value supplied to the store.
        return new IllegalStateException("The system credential store could not complete the operation.");
    }

    @FunctionalInterface
    private interface IndexAction<T> {
        T run(KeyProfileIndex index) throws Exception;
    }

    interface Vault {
        char[] read(String account) throws Exception;
        void write(String account, char[] key) throws Exception;
        void remove(String account) throws Exception;
    }
}
