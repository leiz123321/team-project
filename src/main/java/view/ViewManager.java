package view;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.FlowLayout;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * Owns the menu and keeps each page alive while the user switches screens.
 */
public class ViewManager extends JPanel {
    private final CardLayout cards = new CardLayout();
    private final MainMenuView menu = new MainMenuView();

    public ViewManager() {
        setLayout(cards);
        add(menu, "menu");
    }

    public void addScreen(String title, JComponent page) {
        addScreen(title, page, () -> {
        });
    }

    /**
     * Adds a page with a return button and runs onOpen each time the menu opens it.
     */
    public void addScreen(String title, JComponent page, Runnable onOpen) {
        JPanel screen = new JPanel(new BorderLayout());
        JButton back = new JButton("Back to Menu");
        back.addActionListener(event -> cards.first(this));
        JPanel navigation = new JPanel(new FlowLayout(FlowLayout.LEADING));
        navigation.add(back);
        screen.add(navigation, BorderLayout.NORTH);
        screen.add(page, BorderLayout.CENTER);

        String cardName = Integer.toString(getComponentCount());
        add(screen, cardName);
        menu.addEntry(title, () -> {
            cards.show(this, cardName);
            onOpen.run();
        });
    }
}
