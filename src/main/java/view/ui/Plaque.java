package view.ui;

import java.awt.Color;
import java.awt.geom.Rectangle2D;

/**
 * A button in the manner of the design study: a word in letter-spaced
 * capitals between two gold hairlines that fade out at their ends, with the
 * key that does the same thing in small italics underneath. There is no box.
 * Under the pointer the hairlines brighten, the word warms, and a faint gold
 * light gathers behind it; pressed, the word sinks.
 */
public final class Plaque extends Control {

    /** The width of a plaque with a short word on it. */
    public static final double STANDARD_WIDTH = 230.0;

    private static final double HALF_HEIGHT = 30.0;
    private static final double LABEL_DROP = 8.5;
    private static final double KEY_DROP = 52.0;
    private static final double RULE_REST = 0.5;
    private static final double RULE_WARM = 0.95;
    private static final double GLOW = 0.16;
    private static final double GLOW_PRESSED = 0.08;
    private static final double GLOW_REACH = 1.6;
    private static final double LABEL_ALPHA = 0.94;
    private static final double KEY_ALPHA = 0.7;
    private static final double SINK = 1.5;
    private static final double PRESSED_DIM = 0.12;

    private final double centreX;
    private final double centreY;
    private final double width;
    private final String keyName;
    private final Runnable action;
    private String label;

    /**
     * Creates a plaque.
     *
     * @param animator the animator of the screen
     * @param label the word on the plaque, in capitals
     * @param keyName the key that does the same, as it is shown under the
     *        plaque
     * @param centreX the centre of the plaque, horizontally
     * @param centreY the centre of the plaque, vertically
     * @param width the length of its hairlines
     * @param action what a click does
     */
    public Plaque(Animator animator, String label, String keyName, double centreX, double centreY, double width,
                  Runnable action) {
        super(animator);
        this.label = label;
        this.keyName = keyName;
        this.centreX = centreX;
        this.centreY = centreY;
        this.width = width;
        this.action = action;
    }

    /**
     * Replaces the word on the plaque.
     *
     * @param label the new word, in capitals
     */
    public void setLabel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return this.label;
    }

    /**
     * Does what a click on the plaque does, if the plaque is enabled. The
     * screen calls this when the plaque's key is pressed.
     */
    public void activate() {
        if (isEnabled() && isVisible()) {
            this.action.run();
        }
    }

    @Override
    public boolean contains(double x, double y) {
        return Math.abs(x - this.centreX) <= this.width / 2.0 && Math.abs(y - this.centreY) <= HALF_HEIGHT;
    }

    @Override
    public void paint(Canvas canvas) {
        double warmth = warmth();
        double depth = depth();
        double strength = strength();
        double left = this.centreX - this.width / 2.0;
        double right = this.centreX + this.width / 2.0;
        double top = this.centreY - HALF_HEIGHT;
        double bottom = this.centreY + HALF_HEIGHT;

        // A pool of gold light between the hairlines, gone before it reaches their ends.
        canvas.pool(this.centreX, this.centreY, this.width / 2.0, HALF_HEIGHT * GLOW_REACH, Palette.GOLD,
                (GLOW * warmth + GLOW_PRESSED * depth) * strength,
                new Rectangle2D.Double(left, top, this.width, 2.0 * HALF_HEIGHT));
        double rule = (RULE_REST + (RULE_WARM - RULE_REST) * warmth) * strength;
        canvas.rule(left, right, top, Palette.GOLD, rule, true);
        canvas.rule(left, right, bottom, Palette.GOLD, rule, true);

        Color ink = Palette.alpha(Palette.mix(Palette.IVORY, Palette.WARM_WHITE, warmth),
                LABEL_ALPHA * strength * (1.0 - PRESSED_DIM * depth));
        canvas.text(this.label, Type.PLAQUE, ink, this.centreX, this.centreY + LABEL_DROP + SINK * depth,
                Canvas.CENTER);
        canvas.text(this.keyName, Type.PLAQUE_KEY, Palette.alpha(Palette.GOLD, KEY_ALPHA * strength),
                this.centreX, this.centreY + KEY_DROP, Canvas.CENTER);
    }

    @Override
    protected void released(double x, double y, boolean inside) {
        super.released(x, y, inside);
        if (inside) {
            activate();
        }
    }
}
