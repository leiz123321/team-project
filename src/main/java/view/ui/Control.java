package view.ui;

/**
 * Something on a {@link Screen} that answers to the pointer: a plaque, a
 * rail, a list, a card. A control is not a Swing component; the screen it is
 * on paints it and passes it the pointer in design units.
 *
 * <p>Every control warms while the pointer is over it, sinks while it is
 * pressed, and keeps a third of its strength when it is disabled. The three
 * are eased, and a subclass reads them when it paints. A control that is
 * hidden or shown again fades out or in; the screen does that for it.
 */
public abstract class Control {
    private final Transition warmth;
    private final Transition depth;
    private final Transition strength;
    private final Transition presence;
    private boolean enabled = true;
    private boolean visible = true;

    /**
     * Creates a control.
     *
     * @param animator the animator of the screen the control will be on
     */
    protected Control(Animator animator) {
        this.warmth = animator.transition(0.0, Animator.HOVER_MILLIS);
        this.depth = animator.transition(0.0, Animator.PRESS_MILLIS);
        this.strength = animator.transition(1.0, Animator.FADE_MILLIS);
        this.presence = animator.transition(1.0, Animator.FADE_MILLIS);
    }

    /**
     * Returns whether a point is on this control.
     *
     * @param x the point, horizontally, in design units
     * @param y the point, vertically, in design units
     * @return true if the pointer at that point is over this control
     */
    public abstract boolean contains(double x, double y);

    /**
     * Paints this control.
     *
     * @param canvas the painter of the screen
     */
    public abstract void paint(Canvas canvas);

    /**
     * Returns whether this control answers to the pointer.
     */
    public boolean isEnabled() {
        return this.enabled;
    }

    /**
     * Enables or disables this control. A disabled control stays visible at
     * a third of its strength and ignores the pointer.
     *
     * @param enabled true to let the control answer
     */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        if (enabled) {
            this.strength.setTarget(1.0);
        }
        else {
            this.strength.setTarget(Palette.DISABLED_STRENGTH);
            this.warmth.setTarget(0.0);
            this.depth.setTarget(0.0);
        }
    }

    /**
     * Returns whether this control is on show. A control that has just been
     * hidden is still painted while it fades out, but it is not on show.
     */
    public boolean isVisible() {
        return this.visible;
    }

    /**
     * Shows or hides this control. A hidden control ignores the pointer at
     * once and fades out; a control that is shown again fades in.
     *
     * @param visible true to show the control
     */
    public void setVisible(boolean visible) {
        this.visible = visible;
        if (visible) {
            this.presence.setTarget(1.0);
        }
        else {
            this.presence.setTarget(0.0);
            this.warmth.jumpTo(0.0);
            this.depth.jumpTo(0.0);
        }
    }

    /**
     * Returns how far this control has come on show, from 0 (hidden, not
     * painted) to 1 (there). The screen paints the control at this opacity.
     */
    public double presence() {
        return this.presence.value();
    }

    /**
     * Returns how warm the control is, from 0 (at rest) to 1 (the pointer is
     * over it).
     */
    public double warmth() {
        return this.warmth.value();
    }

    /**
     * Returns how far the control has sunk, from 0 (at rest) to 1 (pressed).
     */
    public double depth() {
        return this.depth.value();
    }

    /**
     * Returns how strongly the control is painted, from a third (disabled) to
     * 1 (enabled).
     */
    public double strength() {
        return this.strength.value();
    }

    /**
     * Called when the pointer comes over this control or moves on it.
     *
     * @param x the pointer, horizontally, in design units
     * @param y the pointer, vertically, in design units
     */
    protected void pointerMoved(double x, double y) {
        this.warmth.setTarget(1.0);
    }

    /**
     * Called when the pointer leaves this control.
     */
    protected void pointerLeft() {
        this.warmth.setTarget(0.0);
        this.depth.setTarget(0.0);
    }

    /**
     * Called when the mouse button goes down on this control.
     *
     * @param x the pointer, horizontally, in design units
     * @param y the pointer, vertically, in design units
     */
    protected void pressed(double x, double y) {
        this.depth.setTarget(1.0);
    }

    /**
     * Called when the pointer moves with the button held down, after a press
     * on this control. The pointer may be outside the control.
     *
     * @param x the pointer, horizontally, in design units
     * @param y the pointer, vertically, in design units
     */
    protected void dragged(double x, double y) {
        // Most controls do nothing while they are dragged.
    }

    /**
     * Called when the mouse button comes up after a press on this control.
     *
     * @param x the pointer, horizontally, in design units
     * @param y the pointer, vertically, in design units
     * @param inside whether the pointer is still on this control, so that the
     *        press counts as a click
     */
    protected void released(double x, double y, boolean inside) {
        this.depth.setTarget(0.0);
    }

    /**
     * Called when the mouse wheel turns with the pointer on this control.
     *
     * @param notches how far the wheel turned; positive is towards the user
     * @return true if the control used the turn
     */
    protected boolean wheelTurned(double notches) {
        return false;
    }
}
