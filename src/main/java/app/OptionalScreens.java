package app;

import java.util.Objects;

import javax.swing.JComponent;

import view.ViewManager;

/** Adds optional team features to the main menu when supplied. */
public final class OptionalScreens {
    private JComponent historyPage;

    /** Registers the history page assembled by the team member responsible for UC4. */
    public OptionalScreens withHistory(JComponent page) {
        historyPage = Objects.requireNonNull(page);
        return this;
    }

    void register(ViewManager screens) {
        if (historyPage != null) {
            screens.addScreen("History", historyPage);
        }
    }
}
