package view;

/**
 * A number that moves to its target over a short time on the clock of the
 * stage: a figure counting up as chips arrive, a caption fading in. It eases
 * out, fast at first and slow at the end, and never overshoots.
 *
 * <p>The table reads its time from the stage and not from the wall, so that
 * what is painted over the picture is, like the picture itself, a function
 * of the state of the table and the time, and nothing else.
 */
final class Glide {
    private static final int EASE_POWER = 3;

    private double from;
    private double target;
    private double start;
    private double seconds;

    /**
     * Creates a number at rest.
     *
     * @param value the value to start at
     */
    Glide(double value) {
        this.from = value;
        this.target = value;
    }

    /**
     * Puts the number at a value at once, without moving.
     *
     * @param value the new value
     */
    void jump(double value) {
        this.from = value;
        this.target = value;
        this.seconds = 0.0;
    }

    /**
     * Starts moving towards a new target from wherever the number is now.
     * Nothing happens if that is already the target.
     *
     * @param newTarget the value to move to
     * @param now the time on the stage clock, in seconds
     * @param duration how long the move takes, in seconds
     */
    void moveTo(double newTarget, double now, double duration) {
        if (newTarget != this.target) {
            this.from = at(now);
            this.target = newTarget;
            this.start = now;
            this.seconds = duration;
        }
    }

    /**
     * Returns the value at a moment.
     *
     * @param now the time on the stage clock, in seconds
     * @return the value, between where the move started and its target
     */
    double at(double now) {
        double value = this.target;
        if (this.seconds > 0.0) {
            double progress = (now - this.start) / this.seconds;
            if (progress < 1.0) {
                double eased = 1.0 - Math.pow(1.0 - Math.max(0.0, progress), EASE_POWER);
                value = this.from + (this.target - this.from) * eased;
            }
        }
        return value;
    }

    /**
     * Returns the value the number is moving to, or rests at.
     */
    double target() {
        return this.target;
    }
}
