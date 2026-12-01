package view.ui;

import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import interface_adapter.ViewManagerModel;
import interface_adapter.ViewModel;

/**
 * The base of every screen of the game. A screen is one Swing component that
 * paints itself: its backdrop, whatever the subclass draws, and its
 * {@link Control}s. Everything is laid out in design units on a frame of 1920
 * by 1080 and scaled to the window, so a screen looks the same at every size
 * and stays sharp on a screen of any density.
 *
 * <p>The screen passes the mouse to its controls in design units, runs the
 * keys a subclass binds, and repaints while anything is easing. A subclass
 * builds its controls in its constructor, binds its keys, and paints the rest
 * in {@link #paintScreen}.
 */
public abstract class Screen extends JComponent {
    private static final long serialVersionUID = 1L;

    private final String viewName;
    private final Backdrop backdrop;
    private final Animator animator;
    private final List<Control> controls = new ArrayList<>();
    private Control hovered;
    private Control held;
    // Whether the screen has been taken off show since the mouse button last came up on it.
    private boolean hidden;

    /**
     * Creates a screen.
     *
     * @param viewName the name the view manager knows this screen by
     * @param backdrop the picture behind everything
     */
    protected Screen(String viewName, Backdrop backdrop) {
        this.viewName = viewName;
        this.backdrop = backdrop;
        this.animator = new Animator(this::repaint);
        setOpaque(true);
        setFocusable(true);
        // The game has no text entry, so a screen takes no part in input methods. Left as it is made, a screen
        // is a passive client of them, and on Windows and Linux a Chinese, Japanese, or Korean input method
        // then composes text out of the letter keys (F, C, R at the table) instead of passing them on.
        enableInputMethods(false);
        setBackground(Palette.GROUND);
        Pointer pointer = new Pointer();
        addMouseListener(pointer);
        addMouseMotionListener(pointer);
        addMouseWheelListener(pointer);
    }

    /**
     * Runs a task on the Swing event thread: at once if this is that thread,
     * and as soon as the thread is free otherwise. A screen applies every
     * change of a view model through this, because use cases answer on a
     * worker thread.
     *
     * @param task what to run
     */
    public static void runOnEventThread(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
        }
        else {
            SwingUtilities.invokeLater(task);
        }
    }

    /**
     * Asks the view manager to show another screen.
     *
     * @param viewManagerModel the model that says which screen is on show
     * @param viewName the name of the screen to show
     */
    public static void switchTo(ViewManagerModel viewManagerModel, String viewName) {
        viewManagerModel.setState(viewName);
        viewManagerModel.firePropertyChanged();
    }

    /**
     * Returns the name the view manager knows this screen by.
     */
    public String getViewName() {
        return this.viewName;
    }

    /**
     * Called by the view manager when this screen becomes the one on show. A
     * subclass asks for the data it displays here.
     */
    public void onShow() {
        // A screen with nothing to refresh does nothing.
    }

    /**
     * Called by the view manager when another screen takes this one's place.
     */
    public void onHide() {
        this.hidden = true;
        leave();
    }

    /**
     * Brings everything that is easing to its end at once. A tool that paints
     * the screen into a picture calls this first, so that the picture shows
     * the settled state.
     */
    public void settle() {
        this.animator.settle();
    }

    /**
     * Presses a key on this screen, as the keyboard would: the action bound
     * to it runs. Tools and tests use this to drive a screen that is not in a
     * window.
     *
     * @param keyCode the key, one of the {@code VK_} constants of
     *        {@link java.awt.event.KeyEvent}
     * @param modifiers the modifier keys held down, as for {@link KeyStroke}
     * @return true if the key is bound on this screen
     */
    public boolean pressKey(int keyCode, int modifiers) {
        Object name = getInputMap(WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(keyCode, modifiers));
        boolean bound = name != null && getActionMap().get(name) != null;
        if (bound) {
            getActionMap().get(name).actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, ""));
        }
        return bound;
    }

    /**
     * Moves the pointer to a point of the design frame, as the mouse would.
     *
     * @param x the point, horizontally, in design units
     * @param y the point, vertically, in design units
     */
    public void pointAt(double x, double y) {
        hover(x, y);
    }

    /**
     * Clicks on a point of the design frame, as the mouse would: the pointer
     * moves there, and the button goes down and comes up.
     *
     * @param x the point, horizontally, in design units
     * @param y the point, vertically, in design units
     */
    public void clickAt(double x, double y) {
        hover(x, y);
        press(x, y);
        release(x, y);
    }

    /**
     * Paints what is particular to this screen, between the backdrop and the
     * controls.
     *
     * @param canvas a painter in design units
     */
    protected abstract void paintScreen(Canvas canvas);

    /**
     * Paints what lies on top of the controls. Most screens have nothing
     * there.
     *
     * @param canvas a painter in design units
     */
    protected void paintOverlay(Canvas canvas) {
        // Nothing lies on top of the controls unless a subclass says so.
    }

    /**
     * Called when the mouse wheel turns and no control under the pointer
     * wants the turn.
     *
     * @param notches how far the wheel turned; positive is towards the user
     */
    protected void wheelTurned(double notches) {
        // A screen with nothing to scroll ignores the wheel.
    }

    /**
     * Returns the animator that drives every transition of this screen.
     */
    protected final Animator animator() {
        return this.animator;
    }

    /**
     * Puts a control on this screen. Controls are painted in the order they
     * were added, and the last one added is the first to be offered the
     * pointer.
     *
     * @param control the control
     * @param <T> the kind of control
     * @return the same control
     */
    protected final <T extends Control> T addControl(T control) {
        this.controls.add(control);
        return control;
    }

    /**
     * Binds a key to an action of this screen. The key works whenever this
     * screen is the one on show in the focused window, whether or not the
     * screen itself has the keyboard focus.
     *
     * @param keyCode the key, one of the {@code VK_} constants of
     *        {@link java.awt.event.KeyEvent}
     * @param modifiers the modifier keys that must be held down, as for
     *        {@link KeyStroke}; 0 for none
     * @param action what the key does
     */
    protected final void bindKey(int keyCode, int modifiers, Runnable action) {
        KeyStroke stroke = KeyStroke.getKeyStroke(keyCode, modifiers);
        String name = stroke.toString();
        getInputMap(WHEN_FOCUSED).put(stroke, name);
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(stroke, name);
        getActionMap().put(name, new KeyAction(action));
    }

    /**
     * Applies every change of a view model on the Swing event thread.
     *
     * @param viewModel the view model to listen to
     * @param apply what to do with its new state; it reads the state itself
     */
    protected final void whenChanged(ViewModel<?> viewModel, Runnable apply) {
        viewModel.addPropertyChangeListener(event -> runOnEventThread(() -> {
            apply.run();
            repaint();
        }));
    }

    /**
     * Takes the keyboard focus as soon as the screen is in a window.
     */
    @Override
    public void addNotify() {
        super.addNotify();
        requestFocusInWindow();
    }

    @Override
    protected final void paintComponent(Graphics graphics) {
        Graphics2D context = (Graphics2D) graphics.create();
        try {
            this.backdrop.paint(context, new Viewport(getWidth(), getHeight()), deviceScaleOf(context));
            paintForeground(context);
        }
        finally {
            context.dispose();
        }
    }

    /**
     * Paints everything of this screen that lies on its backdrop: what the
     * subclass draws, the controls, and what lies on top of them. The screen
     * does this itself whenever it is painted. A screen whose picture is
     * drawn by a child component, as the game table's is by the stage, hands
     * this method to that component, to be called with the component's own
     * graphics context after the picture is drawn.
     *
     * @param graphics a context that draws in the pixels of this screen, with
     *        the origin at its top left corner; it is left as it was
     */
    protected final void paintForeground(Graphics2D graphics) {
        Graphics2D scaled = (Graphics2D) graphics.create();
        try {
            Viewport viewport = new Viewport(getWidth(), getHeight());
            double devicePixel = 1.0 / (viewport.getScale() * deviceScaleOf(scaled));
            viewport.applyTo(scaled);
            Canvas canvas = new Canvas(scaled, viewport.visibleBounds(), devicePixel);
            paintScreen(canvas);
            for (Control control : this.controls) {
                double presence = control.presence();
                if (presence > 0.0) {
                    canvas.withAlpha(presence, () -> control.paint(canvas));
                }
            }
            paintOverlay(canvas);
        }
        finally {
            scaled.dispose();
        }
    }

    /** Returns how many device pixels one pixel of a graphics context takes: 2 on a screen of double density. */
    private static double deviceScaleOf(Graphics2D graphics) {
        double scale = Math.abs(graphics.getTransform().getScaleX());
        if (scale == 0.0) {
            scale = 1.0;
        }
        return scale;
    }

    private Control controlAt(double x, double y) {
        Control found = null;
        for (int i = this.controls.size() - 1; i >= 0 && found == null; i--) {
            Control control = this.controls.get(i);
            if (control.isVisible() && control.isEnabled() && control.contains(x, y)) {
                found = control;
            }
        }
        return found;
    }

    private void hover(double x, double y) {
        Control over = controlAt(x, y);
        if (this.held != null) {
            over = this.held;
        }
        if (over != this.hovered && this.hovered != null) {
            this.hovered.pointerLeft();
        }
        this.hovered = over;
        if (over != null) {
            over.pointerMoved(x, y);
        }
        showCursor(over != null);
        repaint();
    }

    private void press(double x, double y) {
        this.held = controlAt(x, y);
        if (this.held != null) {
            this.held.pressed(x, y);
        }
        repaint();
    }

    private void drag(double x, double y) {
        if (this.held != null) {
            this.held.dragged(x, y);
            repaint();
        }
    }

    private void release(double x, double y) {
        Control released = this.held;
        this.held = null;
        // Cleared here and not in onShow(), which a subclass replaces: only a hiding by this very click counts.
        this.hidden = false;
        if (released != null) {
            released.released(x, y, released.isEnabled() && released.contains(x, y));
        }
        // A click that took this screen off show leaves nothing under the pointer; lighting the control now
        // would show it still lit when the screen comes back.
        if (!this.hidden) {
            hover(x, y);
        }
    }

    private void leave() {
        if (this.hovered != null) {
            this.hovered.pointerLeft();
            this.hovered = null;
        }
        this.held = null;
        showCursor(false);
        repaint();
    }

    private void turnWheel(double x, double y, double notches) {
        Control over = controlAt(x, y);
        if (over == null || !over.wheelTurned(notches)) {
            wheelTurned(notches);
        }
        repaint();
    }

    private void showCursor(boolean overControl) {
        if (!GraphicsEnvironment.isHeadless()) {
            int kind = Cursor.DEFAULT_CURSOR;
            if (overControl) {
                kind = Cursor.HAND_CURSOR;
            }
            if (getCursor().getType() != kind) {
                setCursor(Cursor.getPredefinedCursor(kind));
            }
        }
    }

    /** Runs the action a key is bound to. */
    private static final class KeyAction extends AbstractAction {
        private static final long serialVersionUID = 1L;

        private final Runnable action;

        KeyAction(Runnable action) {
            this.action = action;
        }

        @Override
        public void actionPerformed(ActionEvent event) {
            if (this.action != null) {
                this.action.run();
            }
        }
    }

    /** Turns mouse events into pointer positions in design units. */
    private final class Pointer extends MouseAdapter {
        private double designX(MouseEvent event) {
            return new Viewport(getWidth(), getHeight()).toDesignX(event.getX());
        }

        private double designY(MouseEvent event) {
            return new Viewport(getWidth(), getHeight()).toDesignY(event.getY());
        }

        @Override
        public void mouseMoved(MouseEvent event) {
            hover(designX(event), designY(event));
        }

        @Override
        public void mouseDragged(MouseEvent event) {
            drag(designX(event), designY(event));
        }

        @Override
        public void mousePressed(MouseEvent event) {
            requestFocusInWindow();
            if (SwingUtilities.isLeftMouseButton(event)) {
                hover(designX(event), designY(event));
                press(designX(event), designY(event));
            }
        }

        @Override
        public void mouseReleased(MouseEvent event) {
            if (SwingUtilities.isLeftMouseButton(event)) {
                release(designX(event), designY(event));
            }
        }

        @Override
        public void mouseExited(MouseEvent event) {
            if (Screen.this.held == null) {
                leave();
            }
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent event) {
            turnWheel(designX(event), designY(event), event.getPreciseWheelRotation());
        }
    }
}
