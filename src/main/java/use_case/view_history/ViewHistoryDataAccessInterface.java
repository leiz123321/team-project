package use_case.view_history;

import java.util.List;

import entity.HandRecord;

/**
 * Where the use case "Review past hands" reads the hands that have been played.
 */
public interface ViewHistoryDataAccessInterface {

    /**
     * Returns every finished hand in the history, oldest first.
     *
     * @return the records; empty if no hand has been played yet
     * @throws java.io.UncheckedIOException if the history cannot be read
     */
    List<HandRecord> loadAll();
}
