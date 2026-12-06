package data_access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import entity.HandRecord;

class InMemoryHandHistoryDataAccessObjectTest {

    @Test
    void returnsTheSavedHandsOldestFirst() {
        InMemoryHandHistoryDataAccessObject history = new InMemoryHandHistoryDataAccessObject();
        history.save(record("first"));
        history.save(record("second"));

        List<HandRecord> loaded = history.loadAll();

        assertEquals(List.of("first", "second"), List.of(loaded.get(0).getId(),
                loaded.get(1).getId()));
    }

    @Test
    void changingTheLoadedListDoesNotChangeTheHistory() {
        InMemoryHandHistoryDataAccessObject history = new InMemoryHandHistoryDataAccessObject();
        history.save(record("first"));

        history.loadAll().clear();

        assertEquals(1, history.loadAll().size());
    }

    @Test
    void refusesANullRecord() {
        assertThrows(IllegalArgumentException.class,
                () -> new InMemoryHandHistoryDataAccessObject().save(null));
    }

    private static HandRecord record(String id) {
        return new HandRecord(id, Instant.EPOCH, List.of("You", "Opponent"), List.of("A♠ K♠",
                "2♥ 3♥"),
                List.of(), List.of(), "You", List.of(5, -5));
    }
}
