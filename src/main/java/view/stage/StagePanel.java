package view.stage;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Transparency;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.VolatileImage;
import javax.swing.JComponent;
import javax.swing.Timer;

/**
 * The Swing component that shows a {@link Stage}. It owns the timer that
 * moves the stage clock, renders frames on a thread of its own, and paints
 * the latest finished frame scaled to the component with the frame's aspect
 * ratio kept (letterboxed). A {@link Hud} can paint text and controls on top
 * at the resolution of the screen; the component maps stage pixels to
 * component coordinates and back for it.
 *
 * <p>The Swing event thread is never held up by rendering: the timer only
 * advances the clock and hands the table state to the rendering thread, and
 * painting only draws a finished image.
 */
public final class StagePanel extends JComponent {
    /** Something that paints over the stage at the resolution of the screen. */
    public interface Hud {
        /**
         * Paints the HUD.
         *
         * @param graphics the graphics of the component, in component coordinates
         * @param panel the panel, for {@link #toComponent(Point2D)} and {@link #stageArea()}
         */
        void paint(Graphics2D graphics, StagePanel panel);
    }

    private static final long serialVersionUID = 1L;
    private static final int FRAMES_PER_SECOND = 30;
    private static final int MILLIS_PER_SECOND = 1000;
    private static final double NANOS_PER_SECOND = 1e9;
    /** The clock never jumps further than this in one tick, however long the event thread was busy. */
    private static final double MAX_STEP_SECONDS = 0.25;
    private static final int MAX_THREADS = 8;
    private static final double NANOS_PER_MILLI = 1e6;
    /** A frame that takes longer than this misses 30 frames a second. */
    private static final double PACE_TOO_SLOW_MILLIS = 31;
    /** How many slow frames in a row make the apparitions drop to the next lower sampling. */
    private static final int PACE_SLOW_FRAMES = 2;
    /** The samplings of the apparitions, densest first. */
    private static final int[] PACE_SAMPLES = {Apparitions.FULL_SAMPLES, Apparitions.REDUCED_SAMPLES,
        Apparitions.LOWEST_SAMPLES};
    /**
     * How many times as long a frame with many apparitions takes at the
     * next denser sampling: from reduced to full, and from lowest to
     * reduced.
     */
    private static final double[] PACE_DENSER_COST = {1.75, 1.25};
    /** The denser sampling is taken up again when its frames would stay within this share of the limit ... */
    private static final double PACE_HEADROOM = 0.8;
    /** ... for this many frames in a row. */
    private static final int PACE_QUICK_FRAMES = 60;
    /** How often a frame is handed to the graphics card again when the card lost it. */
    private static final int TEXTURE_ATTEMPTS = 3;
    /** More pixels than the image the graphics card holds can ever have beyond the frame. */
    private static final int TEXTURE_FRINGE = 8;

    private final transient Stage stage;
    private final transient StagePack pack;
    private final int threads;
    private final Timer timer;
    private transient ApparitionRenderer apparitions;
    private transient Hud hud;

    // The stage clock, moved by the timer on the event thread.
    private double clock;
    private long lastTick;

    // Hand-over of the table state to the rendering thread: the newest state wins.
    private final transient Object mailbox = new Object();
    private transient FrameState posted;
    private transient FrameState spare;
    private boolean fresh;
    private boolean running;
    private int run;
    private transient Thread renderThread;

    // The pace of the rendering thread: a running mean of the frame time, and quick frames in a row.
    private int slowFrames;
    private int quickFrames;

    // Hand-over of finished frames to the event thread.
    private final transient Object frames = new Object();
    private transient BufferedImage shown;
    private transient BufferedImage ready;
    private boolean readyFresh;
    /** The frame as the graphics card holds it, for drawing on a screen. */
    private transient VolatileImage texture;

    /**
     * Creates a panel for a stage, rendering with as many threads as the
     * machine has cores, up to eight.
     *
     * @param stage the stage to show
     */
    public StagePanel(Stage stage) {
        this(stage, Math.max(1, Math.min(MAX_THREADS, Runtime.getRuntime().availableProcessors())));
    }

    /**
     * Creates a panel for a stage.
     *
     * @param stage the stage to show
     * @param threads the number of threads to render with
     */
    public StagePanel(Stage stage, int threads) {
        this.stage = stage;
        this.pack = stage.pack();
        this.threads = threads;
        this.clock = stage.clock();
        this.apparitions = new Apparitions(this.pack);
        this.posted = new FrameState(this.pack);
        this.spare = new FrameState(this.pack);
        this.shown = newImage();
        this.ready = newImage();
        this.timer = new Timer(MILLIS_PER_SECOND / FRAMES_PER_SECOND, event -> tick());
        this.timer.setCoalesce(true);
        setOpaque(true);
        setBackground(Color.BLACK);
    }

    private BufferedImage newImage() {
        return new BufferedImage(this.pack.width(), this.pack.height(), BufferedImage.TYPE_INT_RGB);
    }

    /**
     * The stage this panel shows.
     *
     * @return the stage
     */
    public Stage stage() {
        return this.stage;
    }

    /**
     * Sets what paints over the stage.
     *
     * @param newHud the HUD, or null for none
     */
    public void setHud(Hud newHud) {
        this.hud = newHud;
        repaint();
    }

    /**
     * Sets the renderer that draws the apparitions; by default the panel
     * draws them with {@link Apparitions}. It takes effect when the panel is
     * next started.
     *
     * @param renderer the renderer; {@link NoApparitions} draws none
     */
    public void setApparitionRenderer(ApparitionRenderer renderer) {
        this.apparitions = renderer;
    }

    // -- Running --------------------------------------------------------------

    /** Starts the clock and the rendering thread when the panel is put on screen. */
    @Override
    public void addNotify() {
        super.addNotify();
        start();
    }

    /** Stops the clock and the rendering thread when the panel is taken off screen. */
    @Override
    public void removeNotify() {
        stop();
        super.removeNotify();
    }

    /** Starts the clock and the rendering thread. Does nothing if they run already. */
    public void start() {
        synchronized (this.mailbox) {
            if (this.running) {
                return;
            }
            this.running = true;
            this.run++;
            this.fresh = false;
        }
        this.lastTick = System.nanoTime();
        int token = this.run;
        // The thread of an earlier start may still be drawing its last frame, with the same apparitions.
        Thread earlier = this.renderThread;
        this.renderThread = new Thread(() -> {
            if (finished(earlier)) {
                renderLoop(token);
            }
        }, "stage-compositor");
        this.renderThread.setDaemon(true);
        this.renderThread.start();
        this.timer.start();
        tick();
    }

    /** Stops the clock and the rendering thread. The stage keeps its state and its clock. */
    public void stop() {
        this.timer.stop();
        synchronized (this.mailbox) {
            this.running = false;
            this.mailbox.notifyAll();
        }
        if (this.texture != null) {
            this.texture.flush();
            this.texture = null;
        }
    }

    /**
     * Waits for a rendering thread to end.
     *
     * @param thread the thread, or null if there is none
     * @return false if the wait was interrupted, in which case the caller
     *         gives up as well
     */
    private static boolean finished(Thread thread) {
        boolean ended = true;
        if (thread != null) {
            try {
                thread.join();
            }
            catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                ended = false;
            }
        }
        return ended;
    }

    /** One tick of the timer, on the event thread: move the clock, play the cues that are due, post the state. */
    private void tick() {
        long now = System.nanoTime();
        this.clock += Math.min(MAX_STEP_SECONDS, (now - this.lastTick) / NANOS_PER_SECOND);
        this.lastTick = now;
        this.stage.advanceTo(this.clock);
        synchronized (this.mailbox) {
            this.stage.capture(this.posted);
            this.fresh = true;
            this.mailbox.notifyAll();
        }
    }

    /** The rendering thread: render the newest posted state, publish the frame, ask for a repaint. */
    private void renderLoop(int token) {
        StageRenderer renderer = new StageRenderer(this.pack, this.threads);
        renderer.setApparitionRenderer(this.apparitions);
        FrameState state = new FrameState(this.pack);
        BufferedImage target = newImage();
        try {
            while (true) {
                synchronized (this.mailbox) {
                    while (this.running && this.run == token && !this.fresh) {
                        try {
                            this.mailbox.wait();
                        }
                        catch (InterruptedException e) {
                            return;
                        }
                    }
                    if (!this.running || this.run != token) {
                        return;
                    }
                    // Take the posted state and leave the spare one in its place.
                    FrameState taken = this.posted;
                    this.posted = this.spare;
                    this.spare = state;
                    state = taken;
                    this.fresh = false;
                }
                long before = System.nanoTime();
                renderer.render(state, ((DataBufferInt) target.getRaster().getDataBuffer()).getData());
                pace((System.nanoTime() - before) / NANOS_PER_MILLI);
                synchronized (this.frames) {
                    BufferedImage finished = target;
                    target = this.ready;
                    this.ready = finished;
                    this.readyFresh = true;
                }
                repaint();
            }
        }
        finally {
            renderer.close();
        }
    }

    /**
     * Keeps the frame rate: if frames take longer than a frame lasts, the
     * apparitions are sampled less densely, a step at a time, and they go
     * back up when frames have been quick enough for a while. Only the
     * supersampling of the apparitions ever changes; the room is always
     * drawn in full.
     *
     * @param millis how long the last frame took to render
     */
    void pace(double millis) {
        if (!(this.apparitions instanceof Apparitions)) {
            return;
        }
        Apparitions ghosts = (Apparitions) this.apparitions;
        int level = 0;
        while (PACE_SAMPLES[level] != ghosts.samples()) {
            level++;
        }
        this.slowFrames = millis > PACE_TOO_SLOW_MILLIS ? this.slowFrames + 1 : 0;
        boolean quick = level > 0 && millis * PACE_DENSER_COST[level - 1] < PACE_TOO_SLOW_MILLIS * PACE_HEADROOM;
        this.quickFrames = quick ? this.quickFrames + 1 : 0;
        if (this.slowFrames >= PACE_SLOW_FRAMES && level + 1 < PACE_SAMPLES.length) {
            ghosts.setSamples(PACE_SAMPLES[level + 1]);
            this.slowFrames = 0;
            this.quickFrames = 0;
        }
        else if (this.quickFrames >= PACE_QUICK_FRAMES) {
            ghosts.setSamples(PACE_SAMPLES[level - 1]);
            this.slowFrames = 0;
            this.quickFrames = 0;
        }
    }

    // -- Painting -------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setColor(getBackground());
            g.fillRect(0, 0, getWidth(), getHeight());
            synchronized (this.frames) {
                if (this.readyFresh) {
                    BufferedImage finished = this.ready;
                    this.ready = this.shown;
                    this.shown = finished;
                    this.readyFresh = false;
                }
            }
            Rectangle2D area = stageArea();
            Rectangle whole = new Rectangle((int) Math.round(area.getX()), (int) Math.round(area.getY()),
                    (int) Math.round(area.getWidth()), (int) Math.round(area.getHeight()));
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            if (!drawThroughTexture(g, whole)) {
                g.drawImage(this.shown, whole.x, whole.y, whole.width, whole.height, null);
            }
            if (this.hud != null) {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                this.hud.paint(g, this);
            }
        }
        finally {
            g.dispose();
        }
    }

    /**
     * Draws the frame on a screen by way of the graphics card: the frame is
     * copied, pixel for pixel, into an image the card holds, and the card
     * scales that image to the component.
     *
     * <p>Drawn straight to a screen, a frame that has to be scaled is scaled
     * in software into a new image of the size of the window, every time: on
     * a high-density display that is tens of milliseconds on the event
     * thread and some twenty megabytes of garbage for every frame.
     *
     * @param g the graphics of the component
     * @param area where the frame goes, in component coordinates
     * @return false if the graphics are not those of a screen, or the card
     *         kept losing the image; the frame is then still to be drawn
     */
    private boolean drawThroughTexture(Graphics2D g, Rectangle area) {
        GraphicsConfiguration screen = g.getDeviceConfiguration();
        if (screen == null || screen.getDevice().getType() != GraphicsDevice.TYPE_RASTER_SCREEN) {
            return false;
        }
        // An image of the card is measured in the units of the screen; this many of them hold the frame's pixels.
        AffineTransform density = screen.getDefaultTransform();
        int w = (int) Math.ceil(this.pack.width() / density.getScaleX());
        int h = (int) Math.ceil(this.pack.height() / density.getScaleY());
        boolean drawn = false;
        for (int attempt = 0; attempt < TEXTURE_ATTEMPTS && !drawn; attempt++) {
            if (this.texture == null || this.texture.getWidth() != w || this.texture.getHeight() != h
                    || this.texture.validate(screen) == VolatileImage.IMAGE_INCOMPATIBLE) {
                if (this.texture != null) {
                    this.texture.flush();
                }
                this.texture = screen.createCompatibleVolatileImage(w, h, Transparency.OPAQUE);
                this.texture.validate(screen);
            }
            Graphics2D pixels = this.texture.createGraphics();
            try {
                // Without the density of the screen: one pixel of the frame is one pixel of the image.
                pixels.setTransform(new AffineTransform());
                // At a density that is not a whole number the image is a little larger than the frame.
                pixels.setColor(Color.BLACK);
                pixels.fillRect(this.pack.width(), 0, TEXTURE_FRINGE, this.pack.height() + TEXTURE_FRINGE);
                pixels.fillRect(0, this.pack.height(), this.pack.width(), TEXTURE_FRINGE);
                pixels.drawImage(this.shown, 0, 0, null);
            }
            finally {
                pixels.dispose();
            }
            Graphics2D clipped = (Graphics2D) g.create();
            try {
                clipped.clip(area);
                AffineTransform place = new AffineTransform();
                place.translate(area.getX(), area.getY());
                place.scale(area.getWidth() * density.getScaleX() / this.pack.width(),
                        area.getHeight() * density.getScaleY() / this.pack.height());
                clipped.drawImage(this.texture, place, null);
            }
            finally {
                clipped.dispose();
            }
            drawn = !this.texture.contentsLost();
        }
        return drawn;
    }

    // -- Stage pixels and component coordinates -------------------------------

    /**
     * How large a stage pixel is in the component.
     *
     * @return component units per stage pixel
     */
    public double scale() {
        return Math.min(getWidth() / (double) this.pack.width(), getHeight() / (double) this.pack.height());
    }

    /**
     * Where the frame is drawn in the component: centred, with its aspect ratio kept.
     *
     * @return the rectangle in component coordinates
     */
    public Rectangle2D stageArea() {
        double scale = scale();
        double w = this.pack.width() * scale;
        double h = this.pack.height() * scale;
        return new Rectangle2D.Double((getWidth() - w) / 2, (getHeight() - h) / 2, w, h);
    }

    /**
     * Maps a point of the stage to the component.
     *
     * @param stagePoint a point in stage pixels
     * @return the point in component coordinates
     */
    public Point2D toComponent(Point2D stagePoint) {
        Rectangle2D area = stageArea();
        double scale = scale();
        return new Point2D.Double(area.getX() + stagePoint.getX() * scale, area.getY() + stagePoint.getY() * scale);
    }

    /**
     * Maps a rectangle of the stage to the component.
     *
     * @param stageRectangle a rectangle in stage pixels
     * @return the rectangle in component coordinates
     */
    public Rectangle2D toComponent(Rectangle2D stageRectangle) {
        Rectangle2D area = stageArea();
        double scale = scale();
        return new Rectangle2D.Double(area.getX() + stageRectangle.getX() * scale,
                area.getY() + stageRectangle.getY() * scale, stageRectangle.getWidth() * scale,
                stageRectangle.getHeight() * scale);
    }

    /**
     * Maps a point of the component to the stage.
     *
     * @param componentPoint a point in component coordinates
     * @return the point in stage pixels (outside the frame if the point is in a letterbox bar)
     */
    public Point2D toStage(Point2D componentPoint) {
        Rectangle2D area = stageArea();
        double scale = scale();
        return new Point2D.Double((componentPoint.getX() - area.getX()) / scale,
                (componentPoint.getY() - area.getY()) / scale);
    }
}
