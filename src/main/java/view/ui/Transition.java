package view.ui;

/**
 * A number that moves to its target over a short time instead of jumping:
 * how warm a control is under the pointer, how far a plaque has sunk, how
 * visible a message is. It eases out, fast at first and slow at the end, and
 * never overshoots.
 */
public final class Transition {
    private static final double NANOS_PER_MILLI = 1_000_000.0;
    private static final int EASE_POWER = 3;

    private final Animator animator;
    private final double nanos;
    private double from;
    private double to;
    private long startedAt;
    private boolean running;

    /**
     * Creates a transition at rest. Screens get theirs from
     * {@link Animator#transition}.
     *
     * @param animator what keeps the screen repainting while this moves
     * @param initial the value to start at
     * @param millis how long a move takes
     */
    Transition(Animator animator, double initial, int millis) {
        this.animator = animator;
        this.nanos = millis * NANOS_PER_MILLI;
        this.from = initial;
        this.to = initial;
    }

    /**
     * Starts moving towards a new target from wherever the value is now.
     * Nothing happens if that is already the target.
     *
     * @param target the value to move to
     */
    public void setTarget(double target) {
        if (target != this.to) {
            this.from = value();
            this.to = target;
            this.startedAt = this.animator.now();
            this.running = true;
            this.animator.wake();
        }
    }

    /**
     * Puts the value at a target at once, without moving.
     *
     * @param target the new value
     */
    public void jumpTo(double target) {
        this.from = target;
        this.to = target;
        this.running = false;
    }

    /**
     * Returns the value to move to.
     */
    public double getTarget() {
        return this.to;
    }

    /**
     * Returns the value at this moment.
     */
    public double value() {
        double value = this.to;
        if (this.running) {
            double progress = (this.animator.now() - this.startedAt) / this.nanos;
            if (progress >= 1.0) {
                this.running = false;
            }
            else {
                double eased = 1.0 - Math.pow(1.0 - Math.max(0.0, progress), EASE_POWER);
                value = this.from + (this.to - this.from) * eased;
            }
        }
        return value;
    }

    /**
     * Returns whether the value is still on its way to the target.
     */
    public boolean isRunning() {
        if (this.running) {
            value();
        }
        return this.running;
    }
}
