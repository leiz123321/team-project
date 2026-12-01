package view.ui;

import java.awt.Component;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.Window;

import javax.swing.SwingUtilities;

/**
 * Puts the window of the game on the whole screen and takes it back.
 */
public final class FullScreen {

    private FullScreen() {
    }

    /**
     * Makes the window that a component is in fill its screen, or returns it
     * to a window if it already does. Nothing happens for a component that is
     * not in a window, or on a screen that cannot do this.
     *
     * @param component a component of the window
     */
    public static void toggle(Component component) {
        Window window = SwingUtilities.getWindowAncestor(component);
        GraphicsConfiguration configuration = null;
        if (window != null) {
            configuration = window.getGraphicsConfiguration();
        }
        if (configuration != null) {
            GraphicsDevice device = configuration.getDevice();
            if (device.getFullScreenWindow() == window) {
                device.setFullScreenWindow(null);
            }
            else if (device.isFullScreenSupported()) {
                device.setFullScreenWindow(window);
            }
            component.requestFocusInWindow();
        }
    }
}
