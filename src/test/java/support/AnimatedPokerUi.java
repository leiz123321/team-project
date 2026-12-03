package support;

import java.awt.event.KeyEvent;
import java.util.List;

import view.GameTableView;
import view.MainMenuView;
import view.ViewManager;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Drives the same keyboard bindings as a player, with an explicit clock for the windowless stage. */
public final class AnimatedPokerUi {
    private static final List<String> MENU_ENTRIES = List.of("Play", "Opponent", "Chance of Winning", "Quit");

    private AnimatedPokerUi() {
    }

    public static void open(ViewManager app, String title) {
        MainMenuView menu = (MainMenuView) app.getActiveView();
        int item = MENU_ENTRIES.indexOf(title);
        assertTrue(item >= 0, () -> "Unknown menu item: " + title);
        int distance = item - menu.getChosenItem();
        for (int step = 0; step < Math.abs(distance); step++) {
            key(app, distance < 0 ? KeyEvent.VK_UP : KeyEvent.VK_DOWN);
        }
        key(app, KeyEvent.VK_ENTER);
    }

    public static void key(ViewManager app, int keyCode) {
        assertTrue(app.getActiveView().pressKey(keyCode, 0), () -> "Unbound key " + KeyEvent.getKeyText(keyCode));
    }

    public static boolean enabled(ViewManager app, String title) {
        GameTableView table = (GameTableView) app.getActiveView();
        table.advance(0.5);
        switch (title) {
            case "Call 5":
                return table.isCheckOrCallEnabled() && table.getCheckOrCallLabel().trim().matches("CALL +5");
            case "New Hand":
                return table.isNextHandEnabled();
            default:
                throw new IllegalArgumentException("Unknown table action: " + title);
        }
    }

    public static void click(ViewManager app, String title) {
        if (app.getActiveView() instanceof MainMenuView) {
            open(app, title);
            return;
        }
        switch (title) {
            case "Back to Menu":
            case "Back to Opponent Settings":
                key(app, KeyEvent.VK_ESCAPE);
                break;
            case "Provider & API Key":
                key(app, KeyEvent.VK_P);
                break;
            case "Save":
                key(app, KeyEvent.VK_ENTER);
                break;
            case "New Hand":
                assertTrue(enabled(app, title), title);
                key(app, KeyEvent.VK_SPACE);
                break;
            case "Call 5":
                assertTrue(enabled(app, title), title);
                key(app, KeyEvent.VK_C);
                break;
            default:
                throw new IllegalArgumentException("Unknown screen action: " + title);
        }
    }
}
