package view;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.GridLayout;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * The starting screen. Each registered page contributes one menu button.
 */
public class MainMenuView extends JPanel {
    private final JPanel buttons = new JPanel(new GridLayout(0, 1, 0, 8));

    public MainMenuView() {
        super(new GridBagLayout());
        JLabel title = new JLabel("Heads-up poker", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 24f));
        JPanel menu = new JPanel(new BorderLayout(0, 16));
        menu.setBorder(BorderFactory.createEmptyBorder(24, 32, 24, 32));
        menu.add(title, BorderLayout.NORTH);
        menu.add(buttons, BorderLayout.CENTER);
        add(menu);
    }

    void addEntry(String title, Runnable open) {
        JButton button = new JButton(title);
        button.addActionListener(event -> open.run());
        buttons.add(button);
    }
}
