package view.ui;

import java.awt.Color;
import java.awt.Font;

/**
 * A word or two in letter-spaced capitals that can be clicked, with nothing
 * around it: the way back at the top of the game screen, a quick pick under
 * a rail. At rest it is quiet; under the pointer it warms to its full
 * strength, and pressed it sinks. A link can also be lit, to show that what
 * it stands for is the choice in force.
 */
public final class TextLink extends Control {
    private static final double REACH_SIDE = 16.0;
    private static final double REACH_ABOVE = 26.0;
    private static final double REACH_BELOW = 14.0;
    private static final double LIT_ALPHA = 0.95;
    private static final double SINK = 1.0;

    private final Font font;
    private final double baseline;
    private final double anchor;
    private final double restAlpha;
    private final Runnable action;
    private final Transition glow;
    private double x;
    private String text;
    private double width;
    private double reachAbove = REACH_ABOVE;

    /**
     * Creates a link.
     *
     * @param animator the animator of the screen
     * @param text the words, in capitals
     * @param font the font they are set in
     * @param x the horizontal position of the anchor
     * @param baseline the baseline of the words
     * @param anchor where the words sit relative to x: {@link Canvas#LEFT},
     *        {@link Canvas#CENTER}, or {@link Canvas#RIGHT}
     * @param restAlpha the opacity of the words at rest, from 0 to 1
     * @param action what a click does
     */
    public TextLink(Animator animator, String text, Font font, double x, double baseline, double anchor,
                    double restAlpha, Runnable action) {
        super(animator);
        this.font = font;
        this.x = x;
        this.baseline = baseline;
        this.anchor = anchor;
        this.restAlpha = restAlpha;
        this.action = action;
        this.glow = animator.transition(0.0, Animator.FADE_MILLIS);
        setText(text);
    }

    /**
     * Replaces the words.
     *
     * @param text the new words, in capitals
     */
    public void setText(String text) {
        this.text = text;
        this.width = Type.width(text, this.font);
    }

    public String getText() {
        return this.text;
    }

    /**
     * Moves the link along its line.
     *
     * @param x the new horizontal position of the anchor
     */
    public void setX(double x) {
        this.x = x;
    }

    /**
     * Lights the link or lets it go quiet again. A lit link is as bright as
     * one under the pointer.
     *
     * @param lit true to light it
     */
    public void setLit(boolean lit) {
        double target = 0.0;
        if (lit) {
            target = 1.0;
        }
        this.glow.setTarget(target);
    }

    /**
     * Returns whether the link is lit.
     */
    public boolean isLit() {
        return this.glow.getTarget() > 0.0;
    }

    /**
     * Does what a click on the link does, if the link is enabled and on
     * show. The screen calls this when the link's key is pressed.
     */
    public void activate() {
        if (isEnabled() && isVisible()) {
            this.action.run();
        }
    }

    /**
     * Sets how far above its baseline the link answers to the pointer. A
     * link that lies close under another line of links is given less than
     * the usual reach, so that a click meant for the line above cannot land
     * on it.
     *
     * @param units the reach above the baseline, in design units
     */
    public void setReachAbove(double units) {
        this.reachAbove = units;
    }

    /**
     * Returns the middle of the words, horizontally, for a tool that clicks
     * on them.
     */
    public double centreX() {
        return this.x - this.width * this.anchor + this.width / 2.0;
    }

    /**
     * Returns the middle of the words, vertically, for a tool that clicks on
     * them.
     */
    public double centreY() {
        return this.baseline - (this.reachAbove - REACH_BELOW) / 2.0;
    }

    @Override
    public boolean contains(double px, double py) {
        double left = this.x - this.width * this.anchor;
        return px >= left - REACH_SIDE && px <= left + this.width + REACH_SIDE
                && py >= this.baseline - this.reachAbove && py <= this.baseline + REACH_BELOW;
    }

    @Override
    public void paint(Canvas canvas) {
        double bright = Math.max(warmth(), this.glow.value());
        double alpha = (this.restAlpha + (LIT_ALPHA - this.restAlpha) * bright) * strength();
        Color ink = Palette.alpha(Palette.mix(Palette.IVORY, Palette.WARM_WHITE, bright), alpha);
        canvas.haloText(this.text, this.font, ink, this.x, this.baseline + SINK * depth(), this.anchor);
    }

    @Override
    protected void released(double px, double py, boolean inside) {
        super.released(px, py, inside);
        if (inside) {
            activate();
        }
    }
}
