package app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import data_access.FileHandHistoryDataAccessObject;
import entity.HandRecord;
import view.ViewManager;

/**
 * Checks the use case "Review past hands" through the real screens: hands
 * saved to the history file by an earlier run are listed after a restart, and
 * selecting one shows its details.
 */
class HistoryViewIntegrationTest {
    @TempDir
    Path data;

    @Test
    void handsSavedBeforeARestartAreListedAndCanBeOpened() throws Exception {
        FileHandHistoryDataAccessObject earlierRun = new FileHandHistoryDataAccessObject(
                this.data.resolve("hand_history.json"));
        earlierRun.save(new HandRecord("older", Instant.parse("2026-11-30T10:00:00Z"),
                List.of("You", "Opponent"),
                List.of("A♠ K♥", "Q♦ Q♣"), List.of(), List.of("PREFLOP: You posts blind 5",
                "PREFLOP: You folds"),
                "Opponent", List.of(-5, 5)));
        earlierRun.save(new HandRecord("newer", Instant.parse("2026-11-30T11:00:00Z"),
                List.of("Opponent", "You"),
                List.of("7♣ 2♦", "A♠ A♥"), List.of("2♣", "7♦", "J♠"),
                List.of("FLOP: Opponent folds"), "You",
                List.of(-10, 10)));

        ViewManager app = onEdt(() -> {
            ViewManager application = AppBuilder.createApplication(this.data, (context,
                    profile) -> null);
            click(application, "Hand History");
            return application;
        });

        JList<?> list = onEdt(() -> find(app, JList.class, "hand-list"));
        List<String> rows = onEdt(() -> {
            List<String> texts = new ArrayList<>();
            for (int i = 0; i < list.getModel().getSize(); i++) {
                texts.add(list.getModel().getElementAt(i).toString());
            }
            return texts;
        });
        assertEquals(2, rows.size());
        assertTrue(rows.get(0).contains("Won   +10 chips"), rows.get(0));
        assertTrue(rows.get(1).contains("Lost   -5 chips"), rows.get(1));

        onEdt(() -> {
            list.setSelectedIndex(1);
            return null;
        });

        String actions = onEdt(() -> find(app, JTextArea.class, "hand-actions").getText());
        assertEquals("PREFLOP: You posts blind 5\nPREFLOP: You folds", actions);
        assertTrue(onEdt(() -> shows(app, "Your cards: A♠ K♥")));
        assertTrue(onEdt(() -> shows(app, "Opponent won the pot (-5 chips).")));
    }

    @Test
    void anEmptyHistorySaysSo() throws Exception {
        ViewManager app = onEdt(() -> {
            ViewManager application = AppBuilder.createApplication(this.data, (context,
                    profile) -> null);
            click(application, "Hand History");
            return application;
        });

        assertTrue(onEdt(() -> shows(app,
                "No hands have been played yet. Play a hand and it will appear here.")));
    }

    private static <T> T onEdt(Callable<T> work) throws Exception {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Exception> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                result.set(work.call());
            }
            catch (Exception exception) {
                failure.set(exception);
            }
        });
        if (failure.get() != null) {
            throw failure.get();
        }
        return result.get();
    }

    private static void click(Container root, String text) {
        for (Component component : all(root)) {
            if (component instanceof AbstractButton
                    && text.equals(((AbstractButton) component).getText())) {
                ((AbstractButton) component).doClick();
                return;
            }
        }
        throw new AssertionError("no button " + text);
    }

    private static boolean shows(Container root, String text) {
        for (Component component : all(root)) {
            if (component instanceof JLabel) {
                if (text.equals(((JLabel) component).getText())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static <T extends Component> T find(Container root, Class<T> type, String name) {
        for (Component component : all(root)) {
            if (type.isInstance(component) && name.equals(component.getName())) {
                return type.cast(component);
            }
        }
        throw new AssertionError("no " + type.getSimpleName() + " named " + name);
    }

    private static List<Component> all(Container root) {
        List<Component> found = new ArrayList<>();
        for (Component child : root.getComponents()) {
            found.add(child);
            if (child instanceof Container) {
                found.addAll(all((Container) child));
            }
        }
        return found;
    }
}
