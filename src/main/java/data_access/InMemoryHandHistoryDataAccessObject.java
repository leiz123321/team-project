package data_access;

import java.util.ArrayList;
import java.util.List;

import entity.HandRecord;
import use_case.opponent_action.OpponentActionHistoryDataAccessInterface;
import use_case.player_action.PlayerActionHistoryDataAccessInterface;
import use_case.view_history.ViewHistoryDataAccessInterface;

/**
 * Keeps finished hands in memory only, so they are gone when the program
 * ends. It implements the same interfaces as
 * {@link FileHandHistoryDataAccessObject}, which lets unit tests run the use
 * cases without touching any file.
 */
public class InMemoryHandHistoryDataAccessObject implements PlayerActionHistoryDataAccessInterface,
        OpponentActionHistoryDataAccessInterface, ViewHistoryDataAccessInterface {
    private final List<HandRecord> records = new ArrayList<>();

    /**
     * Adds the record of a finished hand to the end of the history.
     *
     * @param record the record to keep
     * @throws IllegalArgumentException if record is null
     */
    @Override
    public void save(HandRecord record) {
        if (record == null) {
            throw new IllegalArgumentException("record must not be null");
        }
        this.records.add(record);
    }

    /**
     * Returns a copy of every saved hand, oldest first.
     */
    @Override
    public List<HandRecord> loadAll() {
        return new ArrayList<>(this.records);
    }
}
