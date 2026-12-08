package data_access.llm;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class SystemApiKeyStoreTest {
    @TempDir Path directory;

    @Test
    void aFreshInstallationCanLoadAndForgetWithoutOpeningANativeStore() {
        Path settings = directory.resolve("new-user");
        SystemApiKeyStore store = new SystemApiKeyStore(settings.resolve("api-key.saved"));
        assertEquals(0, store.load().length);
        store.delete();
        store.delete();
        assertFalse(Files.exists(settings));
    }

    @Test
    void eachProviderConsultsOnlyItsOwnOptInMarker() throws IOException {
        SystemApiKeyStore anthropic = new SystemApiKeyStore(LlmProviders.anthropic(), directory);
        SystemApiKeyStore gemini = new SystemApiKeyStore(LlmProviders.gemini(), directory);
        // Malformed markers allow us to observe which path was read without opening a real keychain.
        Path claudeMarker = Files.createDirectory(directory.resolve("api-key.saved"));
        assertThrows(IllegalStateException.class, anthropic::load);
        assertEquals(0, gemini.load().length);
        gemini.delete();
        Files.delete(claudeMarker);
        Files.createDirectory(directory.resolve("gemini-api-key.saved"));
        assertThrows(IllegalStateException.class, gemini::load);
        assertEquals(0, anthropic.load().length);
        anthropic.delete();
    }

    @Test
    void namedKeysPersistTheirSelectionAndDeleteIndependently() throws IOException {
        MemoryVault vault = new MemoryVault();
        Path marker = directory.resolve("api-key.saved");
        SystemApiKeyStore first = new SystemApiKeyStore(LlmProviders.anthropic(), marker, vault);
        first.save("  Work / 旅行  ", "example-one".toCharArray());
        first.save("work / 旅行", "example-two".toCharArray());
        first.select("Work / 旅行");
        SystemApiKeyStore restarted = new SystemApiKeyStore(LlmProviders.anthropic(), marker, vault);
        assertEquals(List.of("Work / 旅行", "work / 旅行"), restarted.names());
        assertEquals("Work / 旅行", restarted.selectedName());
        assertArrayEquals("example-one".toCharArray(), restarted.load());
        restarted.save("replacement".toCharArray());
        restarted.save("Alpha", "another-example".toCharArray());
        restarted.select("Work / 旅行");
        restarted.delete("work / 旅行");
        assertEquals("Work / 旅行", first.selectedName());
        assertArrayEquals("replacement".toCharArray(), first.load());
        restarted.delete();
        assertEquals("Alpha", first.selectedName());
        assertArrayEquals("another-example".toCharArray(), first.load());
        assertFalse(Files.readString(marker).contains("another-example"));
        first.delete("Alpha");
        assertEquals("", restarted.selectedName());
        assertEquals(List.of(), restarted.names());
        assertEquals(0, restarted.load().length);
        assertFalse(Files.exists(marker));
        assertEquals(0, vault.keys.size());
    }

    @Test
    void oldMarkerExposesDefaultWithoutReadingOrCopyingTheNativeKey() throws IOException {
        Path marker = Files.createFile(directory.resolve("api-key.saved"));
        MemoryVault vault = new MemoryVault();
        vault.keys.put("anthropic-api-key", "legacy-value".toCharArray());
        SystemApiKeyStore store = new SystemApiKeyStore(LlmProviders.anthropic(), marker, vault);
        assertEquals(List.of("Default"), store.names());
        assertEquals("Default", store.selectedName());
        store.save("Office", "office-value".toCharArray());
        store.select("Default");
        assertEquals(0, vault.reads);
        assertArrayEquals("legacy-value".toCharArray(), store.load());
        store.delete("Default");
        assertEquals("Office", store.selectedName());
        assertFalse(vault.keys.containsKey("anthropic-api-key"));
    }

    @Test
    void providersNeverShareTheNativeEntryForTheSameName() {
        MemoryVault vault = new MemoryVault();
        SystemApiKeyStore claude = new SystemApiKeyStore(LlmProviders.anthropic(), directory.resolve("a"), vault);
        SystemApiKeyStore gemini = new SystemApiKeyStore(LlmProviders.gemini(), directory.resolve("b"), vault);
        claude.save("Work", "first".toCharArray());
        gemini.save("Work", "second".toCharArray());
        assertArrayEquals("first".toCharArray(), claude.load());
        gemini.delete();
        assertArrayEquals("first".toCharArray(), claude.load());
    }

    @Test
    void deniedNativeOperationsKeepThePreviousSelectionAndHideSecrets() {
        MemoryVault vault = new MemoryVault();
        SystemApiKeyStore store = new SystemApiKeyStore(LlmProviders.anthropic(), directory.resolve("keys"), vault);
        store.save("First", "example-key".toCharArray());
        vault.locked = true;
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> store.save("Second", "sensitive-example".toCharArray()));
        assertNull(failure.getCause());
        assertFalse(failure.getMessage().contains("sensitive-example"));
        assertThrows(IllegalStateException.class, store::load);
        assertThrows(IllegalStateException.class, store::delete);
        assertEquals(List.of("First"), store.names());
        assertEquals("First", store.selectedName());
        vault.locked = false;
        assertArrayEquals("example-key".toCharArray(), store.load());
        assertThrows(IllegalArgumentException.class, () -> store.select("Absent"));
        store.delete("Absent");
        assertEquals("First", store.selectedName());
    }

    @Test
    void removedNativeEntriesAreReconciledWhenLoading() {
        MemoryVault vault = new MemoryVault();
        SystemApiKeyStore store = new SystemApiKeyStore(LlmProviders.anthropic(), directory.resolve("keys"), vault);
        store.save("Work", "work-value".toCharArray());
        store.save("Default", "home-value".toCharArray());
        vault.keys.remove("anthropic-api-key");
        assertArrayEquals("work-value".toCharArray(), store.load());
        assertEquals(List.of("Work"), store.names());
        vault.keys.clear();
        assertEquals(0, store.load().length);
        assertEquals("", store.selectedName());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS) // Creating symbolic links can require administrator privileges.
    void symbolicLinksCannotRedirectCredentialMetadataOrLocks() throws IOException {
        MemoryVault vault = new MemoryVault();
        Path targetDir = Files.createDirectory(directory.resolve("target"));
        Path alias = Files.createSymbolicLink(directory.resolve("alias"), targetDir);
        Path marker = directory.resolve("keys");
        SystemApiKeyStore linkedDir = new SystemApiKeyStore(LlmProviders.anthropic(), alias.resolve("keys"), vault);
        assertThrows(IllegalStateException.class, () -> linkedDir.save("Home", "example".toCharArray()));
        Path target = Files.writeString(targetDir.resolve("keys"), "existing");
        SystemApiKeyStore store = new SystemApiKeyStore(LlmProviders.anthropic(), marker, vault);
        Files.createSymbolicLink(marker, target);
        assertThrows(IllegalStateException.class, store::names);
        assertThrows(IllegalStateException.class, store::delete);
        Files.delete(marker);
        Files.createSymbolicLink(directory.resolve("keys.lock"), target);
        assertThrows(IllegalStateException.class, () -> store.save("Home", "example".toCharArray()));
        assertEquals("existing", Files.readString(target));
        assertEquals(0, vault.keys.size());
    }

    @Test
    void invalidNamesNeverCreatePersistentState() {
        MemoryVault vault = new MemoryVault();
        Path marker = directory.resolve("keys");
        SystemApiKeyStore store = new SystemApiKeyStore(LlmProviders.anthropic(), marker, vault);
        for (String name : List.of(" ", "Bad\nName", "\u202e", "a".repeat(65))) {
            assertThrows(IllegalArgumentException.class, () -> store.save(name, "example".toCharArray()));
        }
        assertThrows(IllegalArgumentException.class, () -> store.save(null, "example".toCharArray()));
        assertFalse(Files.exists(marker));
        assertEquals(0, vault.keys.size());
    }

    private static final class MemoryVault implements SystemApiKeyStore.Vault {
        private final Map<String, char[]> keys = new HashMap<>();
        private boolean locked;
        private int reads;

        @Override
        public char[] read(String account) {
            reads++;
            if (locked) {
                throw new IllegalStateException("Denied");
            }
            return keys.getOrDefault(account, new char[0]).clone();
        }

        @Override
        public void write(String account, char[] key) {
            if (locked) {
                throw new IllegalStateException(new String(key));
            }
            keys.put(account, key.clone());
        }

        @Override
        public void remove(String account) {
            if (locked) {
                throw new IllegalStateException("Denied");
            }
            keys.remove(account);
        }
    }

    @Test
    void anUnreadableMarkerReportsASafeFailureAndNeverCreatesAPlaintextFile() throws IOException {
        Path blocked = Files.writeString(directory.resolve("not-a-directory"), "original");
        SystemApiKeyStore store = new SystemApiKeyStore(blocked.resolve("api-key.saved"));
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> store.save("synthetic-example".toCharArray()));
        assertNull(error.getCause());
        assertFalse(error.getMessage().contains("synthetic-example"));
        assertEquals("original", Files.readString(blocked));
    }
}
