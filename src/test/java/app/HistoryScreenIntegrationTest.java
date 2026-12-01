package app;

import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import data_access.FileHandHistoryDataAccessObject;
import entity.Action;
import entity.HandRecord;
import support.AnimatedPokerUi;
import view.GameTableView;
import view.HistoryView;
import view.ViewManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HistoryScreenIntegrationTest {
    @Test
    void historyOpensHandsCompletedAtTheTeamTableNewestFirst(@TempDir Path data) throws Exception {
        ViewManager app = onEdt(() -> AppBuilder.createApplication(data, (context, profile) -> Action.fold()));
        GameTableView table = onEdt(() -> {
            AnimatedPokerUi.open(app, "Play");
            return (GameTableView) app.getActiveView();
        });
        awaitTable(table, table::isFoldEnabled, "first hand");
        onEdt(() -> table.pressKey(KeyEvent.VK_F, 0));
        awaitTable(table, table::isNextHandEnabled, "the player's fold");
        onEdt(() -> table.pressKey(KeyEvent.VK_SPACE, 0));
        // The computer is first to act on the second deal and the injected opponent folds.
        FileHandHistoryDataAccessObject store = new FileHandHistoryDataAccessObject(data.resolve("hand_history.json"));
        awaitTable(table, () -> table.isNextHandEnabled() && store.loadAll().size() == 2, "the computer's fold");
        List<HandRecord> played = store.loadAll();
        assertEquals("Opponent", played.get(0).getWinnerName());
        assertEquals("You", played.get(1).getWinnerName());

        HistoryView history = onEdt(() -> {
            AnimatedPokerUi.key(app, KeyEvent.VK_ESCAPE);
            AnimatedPokerUi.open(app, "History");
            return (HistoryView) app.getActiveView();
        });
        await(() -> history.getHandCount() == 2 && played.get(1).getId().equals(history.getShownHandId()),
                "most recent hand on the history screen");
        onEdt(() -> history.pressKey(KeyEvent.VK_DOWN, 0));
        await(() -> played.get(0).getId().equals(history.getShownHandId()), "selected older hand");
    }

    private static void awaitTable(GameTableView table, BooleanSupplier condition, String description) throws Exception {
        await(() -> {
            // Detached Swing components have no paint clock, so advance the real table animation here.
            table.advance(1.0);
            return condition.getAsBoolean();
        }, description);
    }

    private static void await(BooleanSupplier condition, String description) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (!onEdt(condition::getAsBoolean)) {
            assertTrue(System.nanoTime() < deadline, description);
            Thread.sleep(10);
        }
    }

    private static <T> T onEdt(Callable<T> task) throws Exception {
        FutureTask<T> result = new FutureTask<>(task);
        SwingUtilities.invokeAndWait(result);
        return result.get();
    }
}
