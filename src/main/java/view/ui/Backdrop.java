package view.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.lang.ref.SoftReference;

/**
 * The picture behind a screen. All three are made from the same cinematic
 * still of the table, so that the whole game stands in one room: the main
 * menu shows it with its left third in shadow, the game screen shows it
 * dimmed, and the other screens show only its blurred glow under a near-black
 * ground.
 *
 * <p>A backdrop is painted once for a window size and kept as a picture at
 * the resolution of the device; while a control is easing, a frame costs one
 * copy of that picture and the few marks on top of it.
 */
public enum Backdrop {

    /** The still with its left third in shadow, for the main menu. */
    MENU,

    /** The still dimmed evenly, with the near rail in shadow, for the game screen. */
    DIMMED,

    /** A near-black ground with the blurred glow of the still, for every other screen. */
    QUIET;

    private static final String STILL = "/menu/background.jpg";

    private static final float MENU_SHADOW_END = 1150f;
    private static final float[] MENU_SHADOW_STOPS = {0f, 0.42f, 1f};
    private static final double MENU_SHADOW_DEEP = 0.96;
    private static final double MENU_SHADOW_MIDDLE = 0.80;
    private static final float FLOOR_START = 760f;
    private static final double FLOOR_SHADOW = 0.67;

    private static final double DIM = 0.58;
    private static final float CEILING_END = 140f;
    private static final double CEILING_SHADOW = 0.6;
    private static final float RAIL_START = 880f;
    private static final float[] RAIL_STOPS = {0f, 0.55f, 1f};
    private static final double RAIL_MIDDLE = 0.47;
    private static final double RAIL_DEEP = 0.8;

    private static final int BLUR_WIDTH = 14;
    private static final int BLUR_HEIGHT = 8;
    private static final double QUIET_VEIL = 0.72;
    private static final float GLOW_X = 1180f;
    private static final float GLOW_Y = 700f;
    private static final float GLOW_RADIUS = 1500f;
    private static final float[] GLOW_STOPS = {0f, 0.45f, 1f};
    private static final double GLOW_MIDDLE = 0.35;
    private static final double GLOW_EDGE = 0.78;

    private static BufferedImage blurredStill;

    private SoftReference<BufferedImage> cache = new SoftReference<>(null);

    /**
     * Paints this backdrop over the whole of a component.
     *
     * @param graphics a context that draws in component pixels; it is left as
     *        it was
     * @param viewport how the design frame sits in the component
     * @param deviceScale how many device pixels one component pixel takes
     */
    public void paint(Graphics2D graphics, Viewport viewport, double deviceScale) {
        int width = (int) Math.ceil(viewport.getWidth() * deviceScale);
        int height = (int) Math.ceil(viewport.getHeight() * deviceScale);
        BufferedImage image = this.cache.get();
        if (image == null || image.getWidth() != width || image.getHeight() != height) {
            image = render(viewport, deviceScale, width, height);
            this.cache = new SoftReference<>(image);
        }
        AffineTransform transform = graphics.getTransform();
        graphics.setTransform(new AffineTransform());
        graphics.drawImage(image, (int) Math.round(transform.getTranslateX()),
                (int) Math.round(transform.getTranslateY()), null);
        graphics.setTransform(transform);
    }

    private BufferedImage render(Viewport viewport, double deviceScale, int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.scale(deviceScale, deviceScale);
        viewport.applyTo(graphics);
        Canvas canvas = new Canvas(graphics, viewport.visibleBounds(), 1.0 / (viewport.getScale() * deviceScale));
        canvas.fill(canvas.visibleBounds(), Palette.GROUND);
        if (this == MENU) {
            paintMenu(canvas);
        }
        else if (this == DIMMED) {
            paintDimmed(canvas);
        }
        else {
            paintQuiet(canvas);
        }
        graphics.dispose();
        return image;
    }

    /** The left third falls into shadow; the picture stays alive on the right. */
    private static void paintMenu(Canvas canvas) {
        Rectangle2D all = canvas.visibleBounds();
        paintStill(canvas, Pictures.load(STILL));
        canvas.fill(all, new LinearGradientPaint(0f, 0f, MENU_SHADOW_END, 0f, MENU_SHADOW_STOPS, new Color[] {
            Palette.alpha(Palette.GROUND, MENU_SHADOW_DEEP),
            Palette.alpha(Palette.GROUND, MENU_SHADOW_MIDDLE),
            Palette.alpha(Palette.GROUND, 0.0)}));
        canvas.fill(below(all, FLOOR_START), new LinearGradientPaint(0f, FLOOR_START, 0f,
                (float) Viewport.DESIGN_HEIGHT, new float[] {0f, 1f},
                new Color[] {Palette.alpha(Color.BLACK, 0.0), Palette.alpha(Color.BLACK, FLOOR_SHADOW)}));
    }

    /** The whole picture steps back, and the near rail sinks so that controls have a quiet ground. */
    private static void paintDimmed(Canvas canvas) {
        Rectangle2D all = canvas.visibleBounds();
        paintStill(canvas, Pictures.load(STILL));
        canvas.fill(all, Palette.alpha(Palette.GROUND, DIM));
        canvas.fill(all, new LinearGradientPaint(0f, 0f, 0f, CEILING_END, new float[] {0f, 1f},
                new Color[] {Palette.alpha(Color.BLACK, CEILING_SHADOW), Palette.alpha(Color.BLACK, 0.0)}));
        canvas.fill(below(all, RAIL_START), new LinearGradientPaint(0f, RAIL_START, 0f,
                (float) Viewport.DESIGN_HEIGHT, RAIL_STOPS, new Color[] {
                    Palette.alpha(Color.BLACK, 0.0),
                    Palette.alpha(Color.BLACK, RAIL_MIDDLE),
                    Palette.alpha(Color.BLACK, RAIL_DEEP)}));
    }

    /** Only the colour of the room is left: a soft glow where the felt is lit, falling off into black. */
    private static void paintQuiet(Canvas canvas) {
        Rectangle2D all = canvas.visibleBounds();
        paintStill(canvas, blurredStill());
        canvas.fill(all, Palette.alpha(Palette.GROUND, QUIET_VEIL));
        canvas.fill(all, new RadialGradientPaint(GLOW_X, GLOW_Y, GLOW_RADIUS, GLOW_STOPS, new Color[] {
            Palette.alpha(Color.BLACK, 0.0),
            Palette.alpha(Color.BLACK, GLOW_MIDDLE),
            Palette.alpha(Color.BLACK, GLOW_EDGE)}));
    }

    /**
     * Draws the still so that it covers everything on screen, keeping its
     * shape and its centre on the centre of the design frame.
     */
    private static void paintStill(Canvas canvas, BufferedImage still) {
        if (still != null) {
            Rectangle2D all = canvas.visibleBounds();
            double scale = Math.max(all.getWidth() / Viewport.DESIGN_WIDTH, all.getHeight() / Viewport.DESIGN_HEIGHT);
            double width = Viewport.DESIGN_WIDTH * scale;
            double height = Viewport.DESIGN_HEIGHT * scale;
            AffineTransform placement = new AffineTransform();
            placement.translate(all.getCenterX() - width / 2.0, all.getCenterY() - height / 2.0);
            placement.scale(width / still.getWidth(), height / still.getHeight());
            canvas.graphics().drawImage(still, placement, null);
        }
    }

    private static synchronized BufferedImage blurredStill() {
        if (blurredStill == null) {
            BufferedImage still = Pictures.load(STILL);
            if (still != null) {
                blurredStill = Pictures.scaled(still, BLUR_WIDTH, BLUR_HEIGHT);
            }
        }
        return blurredStill;
    }

    private static Rectangle2D below(Rectangle2D all, double top) {
        return new Rectangle2D.Double(all.getX(), top, all.getWidth(), Math.max(0.0, all.getMaxY() - top));
    }
}
