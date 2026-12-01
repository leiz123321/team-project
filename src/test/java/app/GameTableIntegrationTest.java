package app;

import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import data_access.FileHandHistoryDataAccessObject;
import entity.Action;
import entity.ActionType;
import entity.HandRecord;
import support.AnimatedPokerUi;
import view.GameTableView;
import view.ViewManager;
import view.stage.FrameState;
import view.stage.Stage.Slot;
import view.stage.Stage.Spot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameTableIntegrationTest {
    @TempDir
    Path temp;

    @Test
    void raiseCannotGoBelowMinimumAndCallThenFoldIsSaved() throws Exception {
        AtomicInteger computerActions = new AtomicInteger();
        ViewManager app = onEdt(() -> {
            ViewManager application = AppBuilder.createApplication(temp, (context, profile) -> {
                assertFalse(SwingUtilities.isEventDispatchThread());
                computerActions.incrementAndGet();
                return context.isLegal(ActionType.CHECK) ? Action.check() : Action.call();
            });
            AnimatedPokerUi.open(application, "Play");
            return application;
        });
        GameTableView table = onEdt(() -> (GameTableView) app.getActiveView());
        await(table, table::isWagerEnabled, "the small blind's first decision");
        onEdt(() -> {
            assertEquals(5, table.getFigure(Spot.PLAYER_BET));
            assertEquals(10, table.getFigure(Spot.OPPONENT_BET));
            FrameState frame = picture(table);
            for (Slot slot : List.of(Slot.OPPONENT_1, Slot.OPPONENT_2)) {
                assertEquals("back", frame.card(slot.ordinal()));
                assertFalse(frame.isFaceUp(slot.ordinal()));
            }
            assertEquals(FrameState.DEALER_HUMAN, frame.dealer());
            assertFalse(table.isNextHandEnabled());
            assertTrue(table.getCheckOrCallLabel().trim().matches("CALL +5"));

            // The real amount control bounds the wager before it can reach the use case.
            assertTrue(table.pressKey(KeyEvent.VK_R, 0));
            assertTrue(table.isAmountOpen());
            assertTrue(table.pressKey(KeyEvent.VK_HOME, 0));
            assertTrue(table.pressKey(KeyEvent.VK_LEFT, 0));
            assertEquals(20, table.getAmount());
            assertTrue(table.pressKey(KeyEvent.VK_ESCAPE, 0));
            assertFalse(table.isAmountOpen());
            assertEquals(0, computerActions.get());
            assertEquals(5, table.getFigure(Spot.PLAYER_BET));
            assertTrue(table.pressKey(KeyEvent.VK_C, 0));
            return null;
        });

        // The opponent checks once to close preflop and once as first to act on the flop.
        await(table, () -> computerActions.get() == 2 && table.isCheckOrCallEnabled(), "human turn on the flop");
        onEdt(() -> {
            assertEquals("CHECK", table.getCheckOrCallLabel());
            assertEquals(20, table.getFigure(Spot.POT));
            FrameState frame = picture(table);
            assertTrue(frame.isFaceUp(Slot.COMMUNITY_1.ordinal()));
            assertTrue(frame.isFaceUp(Slot.COMMUNITY_2.ordinal()));
            assertTrue(frame.isFaceUp(Slot.COMMUNITY_3.ordinal()));
            assertNull(frame.card(Slot.COMMUNITY_4.ordinal()));
            assertTrue(table.isFoldEnabled());
            assertTrue(table.pressKey(KeyEvent.VK_F, 0));
            return null;
        });
        await(table, table::isNextHandEnabled, "hand settlement");
        List<HandRecord> records = new FileHandHistoryDataAccessObject(temp.resolve("hand_history.json")).loadAll();
        assertEquals(1, records.size());
        assertEquals(3, records.get(0).getBoardCards().size());
        assertEquals(List.of(-10, 10), records.get(0).getChipChanges());
        onEdt(() -> {
            assertFalse(table.getResult().isEmpty());
            assertTrue(table.pressKey(KeyEvent.VK_SPACE, 0));
            return null;
        });
        await(table, () -> computerActions.get() == 3 && table.isCheckOrCallEnabled(), "second-hand blind rotation");
        onEdt(() -> {
            assertEquals(FrameState.DEALER_OPPONENT, picture(table).dealer());
            assertEquals("CHECK", table.getCheckOrCallLabel());
            return null;
        });
    }

    private static FrameState picture(GameTableView table) {
        FrameState frame = new FrameState(table.getStage().pack());
        table.getStage().capture(frame);
        return frame;
    }

    private static void await(GameTableView table, BooleanSupplier ready, String description) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!onEdt(() -> {
            table.advance(0.5);
            return ready.getAsBoolean();
        })) {
            assertTrue(System.nanoTime() < deadline, description);
            Thread.sleep(20);
        }
    }

    private static <T> T onEdt(Callable<T> task) throws Exception {
        FutureTask<T> result = new FutureTask<>(task);
        SwingUtilities.invokeAndWait(result);
        return result.get();
    }
}
