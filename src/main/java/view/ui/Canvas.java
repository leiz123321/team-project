package view.ui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.MultipleGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/**
 * A painter that works in design units. It wraps a graphics context that has
 * been scaled to the window, sets the rendering of type and lines the way the
 * design studies do, and offers the few marks the screens are made of: text
 * set from an anchor, hairline rules that fade out at their ends, plain
 * lines, and diamonds.
 *
 * <p>Hairlines and baselines are moved to the nearest device pixel, so that
 * they stay sharp at every window size and on screens of any density.
 */
public final class Canvas {

    /** The anchor of text that starts at the given position. */
    public static final double LEFT = 0.0;

    /** The anchor of text that is centred on the given position. */
    public static final double CENTER = 0.5;

    /** The anchor of text that ends at the given position. */
    public static final double RIGHT = 1.0;

    private static final double HALF = 0.5;
    private static final float RULE_WIDTH = 1.2f;
    private static final float RULE_FADE = 0.2f;
    private static final float[] RULE_STOPS = {0f, RULE_FADE, 1f - RULE_FADE, 1f};
    private static final double HALO_ALPHA = 0.27;
    private static final double HALO_RADIUS = 1.6;
    private static final double HALO_DROP = 0.6;
    private static final int HALO_STEPS = 6;
    private static final float[] POOL_STOPS = {0f, 0.55f, 1f};
    private static final double POOL_MIDDLE = 0.5;

    private final Graphics2D graphics;
    private final Rectangle2D visible;
    private final double devicePixel;

    /**
     * Creates a painter on a graphics context that already draws in design
     * units.
     *
     * @param graphics the context; its rendering hints are set here
     * @param visible the part of the design plane the component shows
     * @param devicePixel the size of one device pixel, in design units
     */
    public Canvas(Graphics2D graphics, Rectangle2D visible, double devicePixel) {
        this.graphics = graphics;
        this.visible = visible;
        this.devicePixel = devicePixel;
        applyHints(graphics);
    }

    /**
     * Sets the rendering the whole game uses: antialiased shapes, grey-scale
     * antialiased type with fractional metrics, exact stroke geometry, and
     * smooth scaling of pictures.
     *
     * @param graphics the context to prepare
     */
    public static void applyHints(Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    /**
     * Returns the graphics context, which draws in design units, for marks
     * this class has no method for.
     */
    public Graphics2D graphics() {
        return this.graphics;
    }

    /**
     * Returns the part of the design plane that is on screen, in design
     * units. It contains the whole design frame.
     */
    public Rectangle2D visibleBounds() {
        return this.visible;
    }

    /**
     * Returns the size of one device pixel in design units.
     */
    public double devicePixel() {
        return this.devicePixel;
    }

    /**
     * Sets one line of text.
     *
     * @param text the text; nothing is drawn for an empty one
     * @param font the font, sized in design units
     * @param color the colour, with its opacity
     * @param x the horizontal position of the anchor
     * @param y the baseline
     * @param anchor where the text sits relative to x: {@link #LEFT},
     *        {@link #CENTER}, or {@link #RIGHT}
     * @return the width of the text, without the letter-spacing after its
     *         last letter
     */
    public double text(String text, Font font, Color color, double x, double y, double anchor) {
        double width = 0.0;
        if (!text.isEmpty()) {
            TextLayout layout = Type.layout(text, font, this.graphics.getFontRenderContext());
            width = layout.getAdvance() - Type.trackingOf(font);
            this.graphics.setColor(color);
            layout.draw(this.graphics, (float) (x - width * anchor), (float) snapY(x, y, false));
        }
        return width;
    }

    /**
     * Sets one line of text over a picture, with a soft dark halo behind it
     * so that it holds on any part of the picture.
     *
     * @param text the text; nothing is drawn for an empty one
     * @param font the font, sized in design units
     * @param color the colour, with its opacity
     * @param x the horizontal position of the anchor
     * @param y the baseline
     * @param anchor where the text sits relative to x
     * @return the width of the text
     */
    public double haloText(String text, Font font, Color color, double x, double y, double anchor) {
        double width = 0.0;
        if (!text.isEmpty()) {
            TextLayout layout = Type.layout(text, font, this.graphics.getFontRenderContext());
            width = layout.getAdvance() - Type.trackingOf(font);
            float left = (float) (x - width * anchor);
            float baseline = (float) snapY(x, y, false);
            this.graphics.setColor(Palette.alpha(Color.BLACK, HALO_ALPHA * color.getAlpha() / Palette.OPAQUE));
            for (int i = 0; i < HALO_STEPS; i++) {
                double angle = i * 2.0 * Math.PI / HALO_STEPS;
                layout.draw(this.graphics, left + (float) (Math.cos(angle) * HALO_RADIUS),
                        baseline + (float) (Math.sin(angle) * HALO_RADIUS + HALO_DROP));
            }
            this.graphics.setColor(color);
            layout.draw(this.graphics, left, baseline);
        }
        return width;
    }

    /**
     * Draws a horizontal hairline that dies away towards its ends.
     *
     * @param x0 the left end
     * @param x1 the right end
     * @param y the height of the line
     * @param color the colour
     * @param alpha the opacity of the middle of the line, from 0 to 1
     * @param fadeLeft whether the left end fades out too; the right end
     *        always does
     */
    public void rule(double x0, double x1, double y, Color color, double alpha, boolean fadeLeft) {
        rule(x0, x1, y, color, alpha, fadeLeft, RULE_WIDTH);
    }

    /**
     * Draws a horizontal rule of a given weight that dies away towards its
     * ends.
     *
     * @param x0 the left end
     * @param x1 the right end
     * @param y the height of the line
     * @param color the colour
     * @param alpha the opacity of the middle of the line, from 0 to 1
     * @param fadeLeft whether the left end fades out too; the right end
     *        always does
     * @param width the width of the line in design units
     */
    public void rule(double x0, double x1, double y, Color color, double alpha, boolean fadeLeft, double width) {
        if (x1 > x0 && alpha > 0.0) {
            Color solid = Palette.alpha(color, alpha);
            Color clear = Palette.alpha(color, 0.0);
            Color start = solid;
            if (fadeLeft) {
                start = clear;
            }
            Paint paint = new LinearGradientPaint((float) x0, 0f, (float) x1, 0f, RULE_STOPS,
                    new Color[] {start, solid, solid, clear});
            strokeHorizontal(x0, x1, y, paint, width);
        }
    }

    /**
     * Draws a straight line. A horizontal or vertical line is moved onto the
     * device pixel grid and is never thinner than one device pixel.
     *
     * @param x0 the start, horizontally
     * @param y0 the start, vertically
     * @param x1 the end, horizontally
     * @param y1 the end, vertically
     * @param color the colour, with its opacity
     * @param width the width of the line in design units
     */
    public void line(double x0, double y0, double x1, double y1, Color color, double width) {
        if (y0 == y1) {
            strokeHorizontal(x0, x1, y0, color, width);
        }
        else if (x0 == x1) {
            double x = snapX(x0, y0);
            this.graphics.setPaint(color);
            this.graphics.setStroke(stroke(width));
            this.graphics.draw(new Line2D.Double(x, y0, x, y1));
        }
        else {
            this.graphics.setPaint(color);
            this.graphics.setStroke(stroke(width));
            this.graphics.draw(new Line2D.Double(x0, y0, x1, y1));
        }
    }

    /**
     * Fills a diamond: a square standing on one corner.
     *
     * @param x the centre, horizontally
     * @param y the centre, vertically
     * @param radius the distance from the centre to each corner
     * @param color the colour, with its opacity
     */
    public void diamond(double x, double y, double radius, Color color) {
        Path2D path = new Path2D.Double();
        path.moveTo(x, y - radius);
        path.lineTo(x + radius, y);
        path.lineTo(x, y + radius);
        path.lineTo(x - radius, y);
        path.closePath();
        fill(path, color);
    }

    /**
     * Fills a shape.
     *
     * @param shape the shape, in design units
     * @param paint the colour or gradient to fill it with
     */
    public void fill(Shape shape, Paint paint) {
        this.graphics.setPaint(paint);
        this.graphics.fill(shape);
    }

    /**
     * Fills an oval pool of colour that is strongest in its middle and gone
     * at its rim, so that it has no edge.
     *
     * @param centreX the middle of the pool, horizontally
     * @param centreY the middle of the pool, vertically
     * @param radiusX how far the pool reaches to the left and to the right
     * @param radiusY how far the pool reaches up and down
     * @param color the colour of the pool
     * @param alpha the opacity in the middle, from 0 to 1
     * @param within the area that is filled; the pool is cut off at its edge
     */
    public void pool(double centreX, double centreY, double radiusX, double radiusY, Color color, double alpha,
                     Shape within) {
        if (alpha > 0.0) {
            AffineTransform oval = AffineTransform.getTranslateInstance(centreX, centreY);
            oval.scale(radiusX, radiusY);
            Color[] colors = {
                Palette.alpha(color, alpha),
                Palette.alpha(color, alpha * POOL_MIDDLE),
                Palette.alpha(color, 0.0)};
            Point2D middle = new Point2D.Double(0.0, 0.0);
            fill(within, new RadialGradientPaint(middle, 1f, middle, POOL_STOPS, colors,
                    MultipleGradientPaint.CycleMethod.NO_CYCLE, MultipleGradientPaint.ColorSpaceType.SRGB, oval));
        }
    }

    /**
     * Draws the outline of a shape.
     *
     * @param shape the shape, in design units
     * @param paint the colour or gradient of the line
     * @param width the width of the line in design units
     */
    public void outline(Shape shape, Paint paint, double width) {
        this.graphics.setPaint(paint);
        this.graphics.setStroke(stroke(width));
        this.graphics.draw(shape);
    }

    /**
     * Runs some painting at reduced opacity, on top of whatever opacity is
     * already in force.
     *
     * @param alpha the opacity, from 0 to 1
     * @param painting what to paint
     */
    public void withAlpha(double alpha, Runnable painting) {
        double clamped = Math.max(0.0, Math.min(1.0, alpha));
        if (clamped > 0.0) {
            Composite before = this.graphics.getComposite();
            float inherited = 1f;
            if (before instanceof AlphaComposite) {
                inherited = ((AlphaComposite) before).getAlpha();
            }
            this.graphics.setComposite(AlphaComposite.SrcOver.derive((float) (clamped * inherited)));
            painting.run();
            this.graphics.setComposite(before);
        }
    }

    /**
     * Runs some painting clipped to a rectangle.
     *
     * @param bounds the rectangle, in design units
     * @param painting what to paint
     */
    public void withClip(Rectangle2D bounds, Runnable painting) {
        Shape before = this.graphics.getClip();
        this.graphics.clip(bounds);
        painting.run();
        this.graphics.setClip(before);
    }

    /**
     * Returns the position on the device, in device pixels, of a point given
     * in design units.
     *
     * @param x the point, horizontally
     * @param y the point, vertically
     * @return the same point in device pixels
     */
    public Point2D toDevice(double x, double y) {
        return this.graphics.getTransform().transform(new Point2D.Double(x, y), null);
    }

    private void strokeHorizontal(double x0, double x1, double y, Paint paint, double width) {
        double snapped = snapY(x0, y, true);
        this.graphics.setPaint(paint);
        this.graphics.setStroke(stroke(width));
        this.graphics.draw(new Line2D.Double(x0, snapped, x1, snapped));
    }

    private BasicStroke stroke(double width) {
        return new BasicStroke((float) Math.max(width, this.devicePixel), BasicStroke.CAP_BUTT,
                BasicStroke.JOIN_MITER);
    }

    /**
     * Moves a height to the device pixel grid: to the middle of a pixel row
     * for a line, so that it fills that row, and to the edge between two rows
     * for a baseline.
     */
    private double snapY(double x, double y, boolean toPixelCentre) {
        AffineTransform transform = this.graphics.getTransform();
        Point2D device = transform.transform(new Point2D.Double(x, y), null);
        double row = Math.round(device.getY());
        if (toPixelCentre) {
            row = Math.floor(device.getY()) + HALF;
        }
        return inverse(transform, device.getX(), row, y, false);
    }

    private double snapX(double x, double y) {
        AffineTransform transform = this.graphics.getTransform();
        Point2D device = transform.transform(new Point2D.Double(x, y), null);
        return inverse(transform, Math.floor(device.getX()) + HALF, device.getY(), x, true);
    }

    private static double inverse(AffineTransform transform, double deviceX, double deviceY, double fallback,
                                  boolean horizontal) {
        double result = fallback;
        try {
            Point2D design = transform.inverseTransform(new Point2D.Double(deviceX, deviceY), null);
            result = design.getY();
            if (horizontal) {
                result = design.getX();
            }
        }
        catch (NoninvertibleTransformException exception) {
            result = fallback;
        }
        return result;
    }
}
