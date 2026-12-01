package view;

import java.awt.AlphaComposite;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;

import interface_adapter.ViewManagerModel;
import view.ui.Animator;
import view.ui.Backdrop;
import view.ui.Canvas;
import view.ui.Palette;
import view.ui.Screen;
import view.ui.Transition;

/**
 * Shows one screen at a time and switches between them when the view manager
 * model changes. The screen that leaves does not vanish: a picture of it
 * fades out over the screen that arrives, in about a fifth of a second.
 *
 * <p>This component is the content of the window. Screens are registered
 * with {@link #addView}; to show one, set the state of the
 * {@link ViewManagerModel} to its view name and fire the change.
 */
public class ViewManager extends JPanel {
    private static final long serialVersionUID = 1L;

    private static final int CROSS_FADE_MILLIS = 220;
    private static final Runnable NO_ACTION = () -> { };

    private final ViewManagerModel viewManagerModel;
    private final MainMenuView menu = new MainMenuView();
    private final Map<String, Page> views = new LinkedHashMap<>();
    private final Animator animator;
    private final Transition veil;
    private Screen active;
    private BufferedImage leaving;
    private Runnable onMenuOpen = NO_ACTION;
    private boolean detached;

    public ViewManager() {
        this(new ViewManagerModel());
    }

    /**
     * Creates a view manager showing the main menu.
     *
     * @param viewManagerModel says which screen is on show
     */
    public ViewManager(ViewManagerModel viewManagerModel) {
        this.viewManagerModel = viewManagerModel;
        this.animator = new Animator(this::repaint);
        this.veil = this.animator.transition(0.0, CROSS_FADE_MILLIS);
        setLayout(null);
        setOpaque(true);
        setBackground(Palette.GROUND);
        viewManagerModel.addPropertyChangeListener(event -> Screen.runOnEventThread(this::showActiveView));
        register(menu, () -> {
            onMenuOpen.run();
            menu.refreshNotes();
        });
        Screen.switchTo(viewManagerModel, MainMenuView.VIEW_NAME);
    }

    /**
     * Registers a screen under its view name.
     *
     * @param screen the screen
     */
    public void addView(Screen screen) {
        register(screen, NO_ACTION);
    }

    /** Adds a destination to the main menu. Ordinary Swing pages receive a return button. */
    public void addScreen(String title, JComponent page) {
        addScreen(title, page, NO_ACTION);
    }

    /** Runs onOpen each time the destination becomes active. */
    public void addScreen(String title, JComponent page, Runnable onOpen) {
        addScreen(title, page, onOpen, () -> "");
    }

    /** Registers a game screen whose menu note reflects the current session. */
    public void addScreen(String title, Screen page, Supplier<String> menuNote) {
        addScreen(title, page, NO_ACTION, menuNote);
    }

    private void addScreen(String title, JComponent page, Runnable onOpen, Supplier<String> menuNote) {
        Screen screen = page instanceof Screen ? (Screen) page : new SwingPage(title, page, viewManagerModel);
        register(screen, onOpen);
        menu.addEntry(title, menuNote, () -> Screen.switchTo(viewManagerModel, screen.getViewName()));
    }

    private void register(Screen screen, Runnable onOpen) {
        if (views.putIfAbsent(screen.getViewName(), new Page(screen, onOpen)) != null) {
            throw new IllegalArgumentException("A screen is already registered as " + screen.getViewName());
        }
    }

    /** Refreshes menu summaries when a presenter delivers new data. */
    public void refreshMenuNotes() {
        Screen.runOnEventThread(menu::refreshNotes);
    }

    /** Loads menu data on every visit, including the initial menu when already active. */
    public void setOnMenuOpen(Runnable onOpen) {
        onMenuOpen = onOpen;
        if (active == menu) {
            onMenuOpen.run();
            menu.refreshNotes();
        }
    }

    /**
     * Returns the screen registered under a view name.
     *
     * @param viewName the name of the screen
     * @return the screen, or null if there is none of that name
     */
    public Screen getView(String viewName) {
        Page page = this.views.get(viewName);
        return page == null ? null : page.screen;
    }

    /**
     * Returns the screen that is on show, or null before the first one has
     * been shown.
     */
    public Screen getActiveView() {
        return this.active;
    }

    /**
     * Returns whether the picture of the screen that left is still fading
     * out.
     */
    public boolean isFading() {
        return this.leaving != null && this.veil.isRunning();
    }

    /**
     * Returns the animator of the cross-fade, so that a test can move its
     * clock by hand.
     */
    Animator getAnimator() {
        return this.animator;
    }

    /**
     * Ends the cross-fade at once, for a tool that paints this component
     * into a picture.
     */
    public void settle() {
        this.animator.settle();
        this.leaving = null;
        if (this.active != null) {
            this.active.settle();
        }
    }

    @Override
    public void doLayout() {
        if (this.active != null) {
            this.active.setBounds(0, 0, getWidth(), getHeight());
        }
    }

    @Override
    public void paint(Graphics graphics) {
        super.paint(graphics);
        paintLeaving(graphics);
    }

    /**
     * While the picture of the screen that left lies over the screen on
     * show, a repaint that a child asks for itself must start here: painted
     * from the child, it would leave that picture out for a frame. The game
     * table repaints itself thirty times a second.
     */
    @Override
    protected boolean isPaintingOrigin() {
        return this.leaving != null;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        graphics.setColor(getBackground());
        graphics.fillRect(0, 0, getWidth(), getHeight());
    }

    /** Lays the picture of the screen that left over the screen on show, as far as it has not faded. */
    private void paintLeaving(Graphics graphics) {
        double alpha = this.veil.value();
        if (this.leaving != null && alpha > 0.0) {
            Graphics2D faded = (Graphics2D) graphics.create();
            faded.setComposite(AlphaComposite.SrcOver.derive((float) alpha));
            faded.drawImage(this.leaving, 0, 0, getWidth(), getHeight(), null);
            faded.dispose();
        }
        else {
            this.leaving = null;
        }
    }

    /** Puts the screen the model names on show, if it is not there already. */
    private void showActiveView() {
        Page page = this.views.get(this.viewManagerModel.getState());
        if (page != null && page.screen != this.active) {
            Screen next = page.screen;
            Screen previous = this.active;
            if (previous != null) {
                this.leaving = pictureOf(previous);
                previous.onHide();
                remove(previous);
            }
            this.active = next;
            add(next);
            next.setBounds(0, 0, getWidth(), getHeight());
            next.onShow();
            page.onOpen.run();
            next.requestFocusInWindow();
            if (this.leaving != null) {
                this.veil.jumpTo(1.0);
                this.veil.setTarget(0.0);
            }
            revalidate();
            repaint();
        }
    }

    @Override
    public void removeNotify() {
        detached = true;
        if (active != null) {
            active.onHide();
        }
        animator.settle();
        leaving = null;
        super.removeNotify();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        if (detached && active != null) {
            active.onShow();
            views.get(active.getViewName()).onOpen.run();
            active.requestFocusInWindow();
        }
        detached = false;
    }

    private static final class Page {
        private final Screen screen;
        private final Runnable onOpen;

        private Page(Screen screen, Runnable onOpen) {
            this.screen = screen;
            this.onOpen = onOpen;
        }
    }

    /** Hosts team pages that use Swing controls and have no navigation of their own. */
    private static final class SwingPage extends Screen {
        private static final long serialVersionUID = 1L;

        private SwingPage(String title, JComponent content, ViewManagerModel navigation) {
            super(title, Backdrop.QUIET);
            setLayout(new BorderLayout());
            Runnable goBack = () -> switchTo(navigation, MainMenuView.VIEW_NAME);
            JButton back = new JButton("Back to Menu");
            back.addActionListener(event -> goBack.run());
            JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEADING));
            bar.add(back);
            add(bar, BorderLayout.NORTH);
            add(content, BorderLayout.CENTER);
            bindKey(KeyEvent.VK_ESCAPE, 0, goBack);
        }

        @Override
        protected void paintScreen(Canvas canvas) {
            // Swing child components paint the content of this screen.
        }
    }

    /** Paints a screen into a picture at the resolution of the device, or returns null if it has no size yet. */
    private BufferedImage pictureOf(Screen screen) {
        BufferedImage picture = null;
        if (screen.getWidth() > 0 && screen.getHeight() > 0) {
            double scale = 1.0;
            GraphicsConfiguration configuration = getGraphicsConfiguration();
            if (configuration != null) {
                scale = configuration.getDefaultTransform().getScaleX();
            }
            picture = new BufferedImage((int) Math.ceil(screen.getWidth() * scale),
                    (int) Math.ceil(screen.getHeight() * scale), BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = picture.createGraphics();
            graphics.scale(scale, scale);
            screen.paint(graphics);
            graphics.dispose();
        }
        return picture;
    }
}
