package view.ui;

import java.awt.Font;

/**
 * A card, or the empty place for one, that can be clicked. A card lifts a
 * little and gains a gold rim under the pointer and settles back when it is
 * pressed; a card that is set aside is dimmed but can still be clicked; an
 * empty place shows the outline of a card.
 */
public final class CardButton extends Control {
    private static final double LIFT = 4.0;
    private static final double SINK = 3.0;
    private static final double RIM_GROW = 2.5;
    private static final double RIM_ALPHA = 0.9;
    private static final double RIM_STROKE = 1.4;
    private static final double DIMMED = 0.2;
    private static final double MARK_ALPHA = 0.9;
    private static final double MARK_DROP = 0.2;

    private final double x;
    private final double y;
    private final double width;
    private final Runnable action;
    private final Transition presence;
    private final Transition glow;
    private String cardId = "";
    private String mark = "";
    private Font markFont = Type.FIGURE_LARGE;

    /**
     * Creates an empty place.
     *
     * @param animator the animator of the screen
     * @param x the left edge
     * @param y the top edge
     * @param width the width; the height follows from the shape of a card
     * @param action what a click does
     */
    public CardButton(Animator animator, double x, double y, double width, Runnable action) {
        super(animator);
        this.x = x;
        this.y = y;
        this.width = width;
        this.action = action;
        this.presence = animator.transition(1.0, Animator.FADE_MILLIS);
        this.glow = animator.transition(0.0, Animator.FADE_MILLIS);
    }

    /**
     * Puts a card here, or takes it away.
     *
     * @param id the id of the card's face, or an empty text for an empty
     *        place
     */
    public void setCard(String id) {
        this.cardId = id;
    }

    /**
     * Returns the id of the card here, or an empty text if this is an empty
     * place.
     */
    public String getCard() {
        return this.cardId;
    }

    /**
     * Dims the card, to show that it is set aside, or brings it back.
     *
     * @param dimmed true to dim the card
     */
    public void setDimmed(boolean dimmed) {
        double target = 1.0;
        if (dimmed) {
            target = DIMMED;
        }
        this.presence.setTarget(target);
    }

    /**
     * Returns whether the card is dimmed, or on its way to being dimmed.
     */
    public boolean isDimmed() {
        return this.presence.getTarget() < 1.0;
    }

    /**
     * Lights the rim of the card or the place without the pointer, to draw
     * the eye to it.
     *
     * @param lit true to light the rim
     */
    public void setLit(boolean lit) {
        double target = 0.0;
        if (lit) {
            target = 1.0;
        }
        this.glow.setTarget(target);
    }

    /**
     * Returns whether the rim is lit without the pointer, or on its way to
     * being lit.
     */
    public boolean isLit() {
        return this.glow.getTarget() > 0.0;
    }

    /**
     * Sets the text shown in the middle of an empty place, such as the rank
     * of a card that has no suit yet.
     *
     * @param text the text; empty for none
     * @param font the font to set it in
     */
    public void setMark(String text, Font font) {
        this.mark = text;
        this.markFont = font;
    }

    /**
     * Returns the text shown in the middle of an empty place; empty if there
     * is none.
     */
    public String getMark() {
        return this.mark;
    }

    /**
     * Returns the centre of the card, horizontally, for a tool that clicks
     * on it.
     */
    public double centreX() {
        return this.x + this.width / 2.0;
    }

    /**
     * Returns the centre of the card, vertically, for a tool that clicks on
     * it.
     */
    public double centreY() {
        return this.y + this.width * CardArt.ASPECT / 2.0;
    }

    @Override
    public boolean contains(double px, double py) {
        return px >= this.x && px <= this.x + this.width && py >= this.y
                && py <= this.y + this.width * CardArt.ASPECT;
    }

    @Override
    public void paint(Canvas canvas) {
        double strength = strength();
        double light = Math.max(warmth(), this.glow.value());
        if (this.cardId.isEmpty()) {
            CardArt.paintPlace(canvas, this.x, this.y, this.width, light, strength);
            canvas.text(this.mark, this.markFont, Palette.alpha(Palette.IVORY, MARK_ALPHA * strength),
                    this.x + this.width / 2.0, centreY() + this.markFont.getSize2D() * MARK_DROP, Canvas.CENTER);
        }
        else {
            double top = this.y - LIFT * warmth() + SINK * depth();
            CardArt.paint(canvas, this.cardId, this.x, top, this.width, this.presence.value() * strength);
            if (light > 0.0) {
                canvas.outline(CardArt.outline(this.x, top, this.width, RIM_GROW),
                        Palette.alpha(Palette.GOLD, RIM_ALPHA * light * strength), RIM_STROKE);
            }
        }
    }

    @Override
    protected void released(double px, double py, boolean inside) {
        super.released(px, py, inside);
        if (inside) {
            this.action.run();
        }
    }
}
