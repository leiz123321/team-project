package app;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

import interface_adapter.table.TableViewModel;
import view.GameTableView;
import view.ViewManager;

/** Opens the animated main menu in a resizable desktop window. */
public class Main {
    private static final String TITLE = "Vanitas";
    private static final int WIDTH = 1280;
    private static final int HEIGHT = 720;

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", TITLE);
        System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua");
        SwingUtilities.invokeLater(() -> {
            ViewManager screens = AppBuilder.createApplication();
            JFrame frame = new JFrame(TITLE);
            frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            frame.setBackground(Color.BLACK);
            frame.setContentPane(screens);
            screens.setPreferredSize(new Dimension(WIDTH, HEIGHT));
            frame.pack();

            Insets border = frame.getInsets();
            Rectangle desktop = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            int availableWidth = desktop.width - border.left - border.right;
            int availableHeight = desktop.height - border.top - border.bottom;
            double fit = Math.min(1.0, Math.min((double) availableWidth / WIDTH, (double) availableHeight / HEIGHT));
            screens.setPreferredSize(new Dimension((int) (WIDTH * fit), (int) (HEIGHT * fit)));
            frame.pack();
            frame.setMinimumSize(new Dimension(Math.min(960, availableWidth) + border.left + border.right,
                    Math.min(540, availableHeight) + border.top + border.bottom));
            frame.setLocationRelativeTo(null);
            ((GameTableView) screens.getView(TableViewModel.VIEW_NAME)).warmUp();
            frame.setVisible(true);
        });
    }
}
