package app;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/**
 * Opens the heads-up poker main menu.
 */
public class Main {

    /**
     * The main method of the application.
     * Creates a JFrame that allows you to interact with and play against
     * a computer poker opponent. More details can be found in README.md and ARCHITECTURE.md
     *
     * @param args the command-line arguments passed to the application
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Heads-up poker");
            frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
            frame.setContentPane(AppBuilder.createApplication());
            frame.pack();
            frame.setMinimumSize(frame.getSize());
            frame.setLocationByPlatform(true);
            frame.setVisible(true);
        });
    }
}
