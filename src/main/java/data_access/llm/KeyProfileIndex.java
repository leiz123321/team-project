package data_access.llm;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Non-secret metadata. The first name in the file is active. An old empty marker means Default. */
final class KeyProfileIndex {
    private static final String HEADER = "poker-key-profiles-v1";
    private static final int MAX_BYTES = 1024 * 1024;
    final String selected;
    final List<String> names;

    private KeyProfileIndex(String selected, TreeSet<String> names) {
        this.selected = selected;
        this.names = List.copyOf(names);
    }

    private static KeyProfileIndex empty() {
        return new KeyProfileIndex("", new TreeSet<>());
    }

    KeyProfileIndex activate(String name) {
        TreeSet<String> updated = new TreeSet<>(names);
        updated.add(name);
        return new KeyProfileIndex(name, updated);
    }

    KeyProfileIndex remove(String name) {
        TreeSet<String> remaining = new TreeSet<>(names);
        remaining.remove(name);
        if (remaining.isEmpty()) {
            return empty();
        }
        return new KeyProfileIndex(selected.equals(name) ? remaining.first() : selected, remaining);
    }

    static KeyProfileIndex read(Path file) throws IOException {
        byte[] bytes;
        try {
            if (!Files.readAttributes(file.getParent(), BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS).isDirectory()
                    || !Files.readAttributes(file, BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS).isRegularFile()) {
                throw new IOException("Invalid credential metadata location.");
            }
            try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                bytes = input.readNBytes(MAX_BYTES + 1);
            }
        } catch (NoSuchFileException absent) {
            return empty();
        }
        if (bytes.length == 0) {
            return empty().activate(SavedApiKeyStore.DEFAULT_NAME);
        }
        if (bytes.length > MAX_BYTES) {
            throw new IOException("Invalid credential metadata size.");
        }
        String contents = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        String[] lines = contents.split("\n", -1);
        if (lines.length < 2 || !HEADER.equals(lines[0])) {
            throw new IOException("Invalid credential metadata format.");
        }
        TreeSet<String> names = new TreeSet<>();
        for (int i = 1; i < lines.length; i++) {
            String name = lines[i];
            if (!name.equals(SavedApiKeyStore.profileName(name)) || !names.add(name)) {
                throw new IOException("Invalid credential profile name.");
            }
        }
        return new KeyProfileIndex(lines[1], names);
    }

    /** Replaces the snapshot atomically so metadata-only readers need no native-operation lock. */
    void write(Path file) throws IOException {
        if (names.isEmpty()) {
            Files.deleteIfExists(file);
            return;
        }
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        lines.add(selected);
        for (String name : names) {
            if (!name.equals(selected)) {
                lines.add(name);
            }
        }
        byte[] contents = String.join("\n", lines).getBytes(StandardCharsets.UTF_8);
        if (contents.length > MAX_BYTES) {
            throw new IOException("Too many saved key profiles.");
        }
        Path temporary = Files.createTempFile(file.getParent(), "key-profiles-", ".tmp");
        try {
            Files.write(temporary, contents);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
