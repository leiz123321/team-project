package data_access.llm;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Reads and writes the stable provider ID used across launches. */
final class FileProviderSelectionStore {
    private final Path file;

    FileProviderSelectionStore(Path file) {
        this.file = file == null ? null : file.toAbsolutePath();
    }

    String read() {
        if (file == null || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            return Files.readString(file).strip();
        } catch (IOException ignored) {
            return null;
        }
    }

    void save(String id) {
        if (file == null) {
            return;
        }
        try {
            Path directory = Files.createDirectories(file.getParent());
            Path temporary = Files.createTempFile(directory, "llm-provider-", ".tmp");
            try {
                Files.writeString(temporary, id);
                try {
                    Files.move(temporary, file,
                            StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException exception) {
                    Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save the LLM provider preference.",
                    exception);
        }
    }
}
