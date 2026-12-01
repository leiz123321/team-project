package view.ui;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * How the design frame of 1920 by 1080 units sits in a component. The frame
 * is scaled, keeping its shape, to the largest size that fits, and centred;
 * a component of another shape shows more of the background beside or above
 * and below it, never a distorted picture.
 *
 * <p>A viewport cannot be changed; a new one is made when the component is
 * resized.
 */
public final class Viewport {

    /** The width of the design frame, in design units. */
    public static final double DESIGN_WIDTH = 1920.0;

    /** The height of the design frame, in design units. */
    public static final double DESIGN_HEIGHT = 1080.0;

    private static final double HALF = 0.5;

    private final double width;
    private final double height;
    private final double scale;
    private final double originX;
    private final double originY;

    /**
     * Fits the design frame into a component.
     *
     * @param width the width of the component, in its own pixels
     * @param height the height of the component, in its own pixels
     */
    public Viewport(double width, double height) {
        this.width = Math.max(1.0, width);
        this.height = Math.max(1.0, height);
        this.scale = Math.min(this.width / DESIGN_WIDTH, this.height / DESIGN_HEIGHT);
        this.originX = (this.width - DESIGN_WIDTH * this.scale) * HALF;
        this.originY = (this.height - DESIGN_HEIGHT * this.scale) * HALF;
    }

    public double getWidth() {
        return this.width;
    }

    public double getHeight() {
        return this.height;
    }

    /**
     * Returns how many component pixels one design unit takes.
     */
    public double getScale() {
        return this.scale;
    }

    /**
     * Converts a horizontal position in the component to design units.
     *
     * @param x the position in component pixels
     * @return the position in the design frame
     */
    public double toDesignX(double x) {
        return (x - this.originX) / this.scale;
    }

    /**
     * Converts a vertical position in the component to design units.
     *
     * @param y the position in component pixels
     * @return the position in the design frame
     */
    public double toDesignY(double y) {
        return (y - this.originY) / this.scale;
    }

    /**
     * Returns the part of the design plane that the component shows, in
     * design units. It always contains the whole design frame, and is larger
     * than it when the component has another shape.
     */
    public Rectangle2D visibleBounds() {
        return new Rectangle2D.Double(toDesignX(0.0), toDesignY(0.0),
                this.width / this.scale, this.height / this.scale);
    }

    /**
     * Makes a graphics context draw in design units: after this call, the
     * point (0, 0) is the top left corner of the design frame.
     *
     * @param graphics a context that draws in component pixels
     */
    public void applyTo(Graphics2D graphics) {
        graphics.translate(this.originX, this.originY);
        graphics.scale(this.scale, this.scale);
    }
}
