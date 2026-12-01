package use_case.view_history;

import java.util.List;

import entity.HandRecord;

/**
 * Where the use case "Review past hands" finds the records of the hands that
 * have been played.
 */
public interface ViewHistoryDataAccessInterface {

    /**
     * Returns the record of every hand in the history.
     *
     * @return the records, oldest first; an empty list if there are none
     */
    List<HandRecord> loadAll();
}
