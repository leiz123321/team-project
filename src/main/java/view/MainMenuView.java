package view;

import java.awt.Window;
import java.awt.event.KeyEvent;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import javax.swing.SwingUtilities;

import interface_adapter.table.TableState;
import view.ui.Backdrop;
import view.ui.Canvas;
import view.ui.FullScreen;
import view.ui.ItemList;
import view.ui.KeyHints;
import view.ui.Palette;
import view.ui.Screen;
import view.ui.Type;

/**
 * The main menu: the name of the game alone over a cinematic still, and five
 * items. Beside each item stands a quiet remark that says what is behind it:
 * whether a match is under way, how the opponent is set to play, and how many
 * hands the history keeps.
 *
 * <p>Up and Down choose an item and Enter opens it; the mouse does the same
 * by pointing and clicking. F puts the window on the whole screen and takes
 * it back.
 */
public class MainMenuView extends Screen {

    /** The name the view manager knows the main menu by. */
    public static final String VIEW_NAME = "main menu";

    private static final long serialVersionUID = 1L;

    private static final String TITLE = "VANITAS";
    private static final String STRAPLINE = "Something for nothing.";
    private static final String QUIT = "QUIT";

    private static final String NEW_MATCH = "New match";
    private static final String CONTINUE_MATCH = "Continue the match · hand ";
    private static final String NO_HANDS = "No hands yet";
    private static final String ONE_HAND = "1 hand kept";
    private static final String HANDS_KEPT = " hands kept";

    private static final double TITLE_LEFT = 146.0;
    private static final double TITLE_BASELINE = 338.0;
    private static final double TITLE_ALPHA = 0.97;
    private static final double RULE_LEFT = 150.0;
    private static final double RULE_RIGHT = 760.0;
    private static final double RULE_Y = 392.0;
    private static final double RULE_ALPHA = 0.6;
    private static final double STRAPLINE_LEFT = 156.0;
    private static final double STRAPLINE_BASELINE = 448.0;
    private static final double STRAPLINE_ALPHA = 0.92;
    private static final double ITEMS_LEFT = 178.0;
    private static final double FIRST_ITEM_BASELINE = 600.0;
    private static final double ITEM_PITCH = 74.0;
    private static final double HINTS_LEFT = 156.0;
    private static final double HINTS_BASELINE = 1026.0;

    private final List<Entry> entries = new ArrayList<>();
    private final ItemList items;

    public MainMenuView() {
        super(VIEW_NAME, Backdrop.MENU);
        this.items = addControl(new ItemList(animator(), ITEMS_LEFT, FIRST_ITEM_BASELINE, ITEM_PITCH, Type.ITEM,
                Type.NOTE, true));
        this.items.setItems(List.of(QUIT));
        this.items.onActivate(this::open);

        bindKey(KeyEvent.VK_UP, 0, () -> this.items.moveChoice(-1));
        bindKey(KeyEvent.VK_DOWN, 0, () -> this.items.moveChoice(1));
        bindKey(KeyEvent.VK_ENTER, 0, () -> open(this.items.getChosen()));
        bindKey(KeyEvent.VK_SPACE, 0, () -> open(this.items.getChosen()));
        bindKey(KeyEvent.VK_F, 0, () -> FullScreen.toggle(this));
    }

    /** Registers a destination immediately above Quit, keeping menu and routing in the same order. */
    void addEntry(String title, Supplier<String> note, Runnable open) {
        entries.add(new Entry(title.toUpperCase(Locale.ROOT), note, open));
        List<String> labels = new ArrayList<>();
        for (Entry entry : entries) {
            labels.add(entry.title);
        }
        labels.add(QUIT);
        items.setItems(labels);
        refreshNotes();
    }

    void refreshNotes() {
        for (int index = 0; index < entries.size(); index++) {
            items.setNote(index, entries.get(index).note.get());
        }
        repaint();
    }

    /**
     * Returns the position of the chosen item, from 0 at the top.
     */
    public int getChosenItem() {
        return this.items.getChosen();
    }

    /**
     * Returns the remark beside an item, as it is shown.
     *
     * @param index the position of the item, from 0 at the top
     * @return the remark; empty if the item has none
     */
    public String getNote(int index) {
        return this.items.getNote(index);
    }

    @Override
    protected void paintScreen(Canvas canvas) {
        canvas.text(TITLE, Type.TITLE, Palette.alpha(Palette.IVORY, TITLE_ALPHA), TITLE_LEFT, TITLE_BASELINE,
                Canvas.LEFT);
        canvas.rule(RULE_LEFT, RULE_RIGHT, RULE_Y, Palette.GOLD, RULE_ALPHA, false);
        canvas.text(STRAPLINE, Type.STRAPLINE, Palette.alpha(Palette.GOLD, STRAPLINE_ALPHA), STRAPLINE_LEFT,
                STRAPLINE_BASELINE, Canvas.LEFT);
        KeyHints.paint(canvas, HINTS_LEFT, HINTS_BASELINE, 1.0,
                "" + KeyHints.UP + ' ' + KeyHints.DOWN, "choose", "ENTER", "open", "F", "full screen");
    }

    /** Opens what is behind an item. */
    private void open(int item) {
        if (item == entries.size()) {
            quit();
        }
        else {
            entries.get(item).open.run();
        }
    }

    /** Closes the window, as its close button would; what happens then is the window's business. */
    private void quit() {
        Window window = SwingUtilities.getWindowAncestor(this);
        if (window != null) {
            window.dispatchEvent(new WindowEvent(window, WindowEvent.WINDOW_CLOSING));
        }
    }

    /** The summary shown beside OPPONENT for the selected style and aggression. */
    public static String opponentNote(String style, int percent) {
        return OpponentWording.summarise(style, percent);
    }

    /** Says whether PLAY takes up a match that is under way, and at which hand. */
    public static String playNote(TableState table) {
        String note = NEW_MATCH;
        if (table.getHandNumber() > 0 && !table.isMatchOver()) {
            int hand = table.getHandNumber();
            if (!table.isHandInProgress()) {
                hand++;
            }
            note = CONTINUE_MATCH + hand;
        }
        return note;
    }

    /** The number of hands currently available to review. */
    public static String historyNote(int hands) {
        String note = hands + HANDS_KEPT;
        if (hands == 0) {
            note = NO_HANDS;
        }
        else if (hands == 1) {
            note = ONE_HAND;
        }
        return note;
    }

    private static final class Entry {
        private final String title;
        private final Supplier<String> note;
        private final Runnable open;

        private Entry(String title, Supplier<String> note, Runnable open) {
            this.title = title;
            this.note = note;
            this.open = open;
        }
    }
}
