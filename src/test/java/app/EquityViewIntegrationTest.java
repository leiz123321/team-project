package app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import entity.Action;
import support.AnimatedPokerUi;
import view.EquityView;
import view.ViewManager;

class EquityViewIntegrationTest {

    @Test
    void choosingCardsShowsTheirChancesAndMistakesAreExplained() throws Exception {
        EquityView view = onEdt(AppBuilder::createEquityView);
        // Nothing has been worked out yet: the cards and the three chances show a dash.
        assertEquals(4L, (long) onEdt(() -> labelCount(view, "—")));

        // Before the flop: a pair of aces, read from the table.
        choose(view, "hole-1", "A♠");
        choose(view, "hole-2", "A♥");
        click(view, "Calculate");
        await(() -> hasLabel(view, "84.9%") && hasLabel(view, "Before the flop"), "the chances before the flop");
        assertTrue(onEdt(() -> hasLabel(view, "A♠ A♥  |  no community cards")));
        // Only the 6 ways to be dealt two aces, of 1326, are at least as strong: the top 0.5%.
        assertTrue(onEdt(() -> hasLabel(view, "Starting hand: ranked 1st of 169, in the top 0.5% of all starting hands.")));

        // Two community cards are not a situation that can happen, and the old chances are taken away.
        choose(view, "board-1", "K♦");
        choose(view, "board-2", "7♣");
        click(view, "Calculate");
        await(() -> hasLabel(view, "Enter 0, 3, 4, or 5 community cards"), "the board size message");
        assertFalse(onEdt(() -> hasLabel(view, "84.9%")));

        // The same card twice is refused.
        choose(view, "board-3", "A♠");
        click(view, "Calculate");
        await(() -> hasLabel(view, "A♠ was entered more than once"), "the duplicate card message");

        // On the flop every outcome is counted.
        choose(view, "board-3", "2♥");
        click(view, "Calculate");
        await(() -> hasLabel(view, "On the flop") && hasLabel(view, "Exact"), "the chances on the flop");
        assertTrue(onEdt(() -> hasLabel(view, "A♠ A♥  |  K♦ 7♣ 2♥")));
        assertTrue(onEdt(() -> hasLabel(view, "Your hand: Pair")));
        assertFalse(onEdt(() -> hasLabel(view, "Starting hand")));
        assertFalse(onEdt(() -> hasLabel(view, "more than once")));

        click(view, "Clear");
        assertTrue(onEdt(() -> {
            for (String slot : new String[] {"hole-1", "hole-2", "board-1", "board-2", "board-3"}) {
                assertEquals("", combo(view, slot).getSelectedItem(), slot);
            }
            return !hasLabel(view, "On the flop") && !hasLabel(view, "%");
        }));
    }

    @Test
    void randomButtonsFillTheirRowsAndTheOpponentsCardsAreUsedWhenChosen() throws Exception {
        EquityView view = onEdt(AppBuilder::createEquityView);
        String[] slots = {"hole-1", "hole-2", "board-1", "board-2", "board-3", "board-4", "board-5",
            "opponent-1", "opponent-2"};

        for (String group : new String[] {"hole", "flop", "turn", "river"}) {
            clickNamed(view, "random-" + group);
        }
        List<String> chosen = onEdt(() -> selectedIn(view, slots));
        assertEquals(List.of("", ""), chosen.subList(7, 9), "the opponent's cards stay empty");
        assertEquals(7, new HashSet<>(chosen.subList(0, 7)).size(), "seven different cards: " + chosen);
        assertFalse(chosen.subList(0, 7).contains(""));
        click(view, "Calculate");
        await(() -> hasLabel(view, "On the river") && hasLabel(view, "%"), "the chances on the river");

        clickNamed(view, "random-opponent");
        List<String> withOpponent = onEdt(() -> selectedIn(view, slots));
        assertEquals(9, new HashSet<>(withOpponent).size(), "nine different cards: " + withOpponent);
        assertEquals(chosen.subList(0, 7), withOpponent.subList(0, 7), "the other rows are left alone");
        click(view, "Calculate");
        await(() -> hasLabel(view, "  vs  " + withOpponent.get(7) + " " + withOpponent.get(8))
                && hasLabel(view, "against the opponent's two cards"), "the chances against the opponent");

        choose(view, "opponent-2", "");
        click(view, "Calculate");
        await(() -> hasLabel(view, "Enter both of the opponent's cards"), "the opponent card count message");

        click(view, "Clear");
        assertEquals(List.of("", "", "", "", "", "", "", "", ""), onEdt(() -> selectedIn(view, slots)));
    }

    @Test
    void theMainMenuOpensTheChanceOfWinningScreen(@TempDir Path data) throws Exception {
        ViewManager app = onEdt(() -> AppBuilder.createApplication(data, (context, profile) -> Action.check()));
        assertFalse(onEdt(() -> equityScreenOnShow(app)), "the menu shows first");

        // The animated main menu is painted rather than built from buttons, so it is driven by its keys.
        onEdt(() -> {
            AnimatedPokerUi.open(app, "Chance of Winning");
            return null;
        });

        assertTrue(onEdt(() -> equityScreenOnShow(app)));
    }

    private static boolean equityScreenOnShow(ViewManager app) {
        return contents(app).filter(EquityView.class::isInstance)
                .anyMatch(EquityViewIntegrationTest::isOnVisibleCard);
    }

    /** True if the component and every container above it, up to the menu, is visible. */
    private static boolean isOnVisibleCard(Component component) {
        for (Component c = component; c != null && !(c instanceof ViewManager); c = c.getParent()) {
            if (!c.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static List<String> selectedIn(EquityView view, String... slots) {
        List<String> cards = new ArrayList<>();
        for (String slot : slots) {
            cards.add((String) combo(view, slot).getSelectedItem());
        }
        return cards;
    }

    private static void clickNamed(EquityView view, String name) throws Exception {
        onEdt(() -> {
            contents(view).filter(JButton.class::isInstance).map(JButton.class::cast)
                    .filter(button -> name.equals(button.getName())).findFirst().orElseThrow().doClick(0);
            return null;
        });
    }

    private static void choose(EquityView view, String slot, String card) throws Exception {
        onEdt(() -> {
            combo(view, slot).setSelectedItem(card);
            return null;
        });
    }

    private static void click(EquityView view, String label) throws Exception {
        await(() -> button(view, label).isEnabled(), label + " enabled");
        onEdt(() -> {
            button(view, label).doClick(0);
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    private static JComboBox<String> combo(EquityView view, String name) {
        return contents(view).filter(JComboBox.class::isInstance)
                .filter(component -> name.equals(component.getName()))
                .map(component -> (JComboBox<String>) component)
                .findFirst().orElseThrow();
    }

    private static JButton button(EquityView view, String label) {
        return contents(view).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> label.equals(button.getText())).findFirst().orElseThrow();
    }

    private static boolean hasLabel(EquityView view, String text) {
        return labelCount(view, text) > 0;
    }

    private static long labelCount(EquityView view, String text) {
        return contents(view).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .filter(label -> label.getText() != null && label.getText().contains(text)).count();
    }

    private static Stream<Component> contents(Component root) {
        if (root instanceof Container) {
            return Stream.concat(Stream.of(root), Stream.of(((Container) root).getComponents())
                    .flatMap(EquityViewIntegrationTest::contents));
        }
        return Stream.of(root);
    }

    private static void await(BooleanSupplier condition, String description) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!onEdt(condition::getAsBoolean)) {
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
