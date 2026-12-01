package view.ui;

import java.awt.Color;
import java.util.function.IntConsumer;

/**
 * The amount control of the design study: a hairline rail with small ticks
 * under it and a gold diamond riding on it. The part of the rail behind the
 * diamond is gold. The diamond follows a drag, jumps to a click, and steps
 * with the mouse wheel; the screen moves it with the arrow keys.
 */
public final class RailSlider extends Control {
    private static final int TICKS = 20;
    private static final int MAJOR_EVERY = 5;
    private static final double TICK_GAP = 6.0;
    private static final double MAJOR_LENGTH = 7.0;
    private static final double MINOR_LENGTH = 3.5;
    private static final double MAJOR_ALPHA = 0.5;
    private static final double MINOR_ALPHA = 0.25;
    private static final double RAIL_ALPHA = 0.24;
    private static final double RAIL_WIDTH = 1.2;
    private static final double FILL_ALPHA = 0.95;
    private static final double FILL_WIDTH = 1.6;
    private static final double THUMB_RADIUS = 9.0;
    private static final double THUMB_GROWTH = 1.6;
    private static final double THUMB_SINK = 1.0;
    private static final double CORE_RADIUS = 4.0;
    private static final double END_GAP = 18.0;
    private static final double END_DROP = 7.0;
    private static final double END_ALPHA = 0.5;
    private static final double REACH_ABOVE = 22.0;
    private static final double REACH_BELOW = 26.0;
    private static final double REACH_SIDE = 16.0;

    private final double left;
    private final double right;
    private final double y;
    private final Transition position;
    private int minimum;
    private int maximum;
    private IntConsumer onChange = value -> { };
    private int value;
    private double wheel;
    private String minimumText;
    private String maximumText;

    /**
     * Creates a rail.
     *
     * @param animator the animator of the screen
     * @param left where the rail starts
     * @param right where the rail ends
     * @param y the height of the rail
     * @param minimum the value at the left end
     * @param maximum the value at the right end; larger than the minimum
     */
    public RailSlider(Animator animator, double left, double right, double y, int minimum, int maximum) {
        super(animator);
        this.left = left;
        this.right = right;
        this.y = y;
        this.minimum = minimum;
        this.maximum = maximum;
        this.value = minimum;
        this.minimumText = String.valueOf(minimum);
        this.maximumText = String.valueOf(maximum);
        this.position = animator.transition(0.0, Animator.PRESS_MILLIS);
    }

    public int getValue() {
        return this.value;
    }

    /**
     * Gives the rail another range, for a rail whose ends depend on what is
     * being chosen. The diamond goes to the left end at once, the two ends
     * are written as numbers again, and the listener is not told.
     *
     * @param newMinimum the value at the left end
     * @param newMaximum the value at the right end; larger than the minimum
     * @throws IllegalArgumentException if the maximum is not larger than the
     *         minimum
     */
    public void setRange(int newMinimum, int newMaximum) {
        if (newMaximum <= newMinimum) {
            throw new IllegalArgumentException("the right end of a rail must be larger than its left end");
        }
        this.minimum = newMinimum;
        this.maximum = newMaximum;
        this.value = newMinimum;
        this.wheel = 0.0;
        this.minimumText = String.valueOf(newMinimum);
        this.maximumText = String.valueOf(newMaximum);
        this.position.jumpTo(0.0);
    }

    /**
     * Puts the diamond at a value without telling the listener, to show a
     * value that was set elsewhere.
     *
     * @param newValue the value; brought into the range of the rail
     */
    public void setValue(int newValue) {
        this.value = clamp(newValue);
        this.position.setTarget(fractionOf(this.value));
    }

    /**
     * Moves the diamond by a number of steps, as the arrow keys and the mouse
     * wheel do, and tells the listener if the value changed.
     *
     * @param steps how far to move; negative is to the left
     */
    public void step(int steps) {
        change(clamp(this.value + steps), false);
    }

    /**
     * Sets what is written at the two ends of the rail.
     *
     * @param minimumLabel the text at the left end
     * @param maximumLabel the text at the right end
     */
    public void setEndLabels(String minimumLabel, String maximumLabel) {
        this.minimumText = minimumLabel;
        this.maximumText = maximumLabel;
    }

    /**
     * Sets what happens when the user moves the diamond.
     *
     * @param listener is given the new value
     */
    public void onChange(IntConsumer listener) {
        this.onChange = listener;
    }

    /**
     * Returns where on the rail a value sits, for a tool that clicks on it.
     *
     * @param ofValue the value
     * @return the horizontal position in design units
     */
    public double xOf(int ofValue) {
        return this.left + (this.right - this.left) * fractionOf(clamp(ofValue));
    }

    public double getY() {
        return this.y;
    }

    @Override
    public boolean contains(double px, double py) {
        return px >= this.left - REACH_SIDE && px <= this.right + REACH_SIDE
                && py >= this.y - REACH_ABOVE && py <= this.y + REACH_BELOW;
    }

    @Override
    public void paint(Canvas canvas) {
        double strength = strength();
        double at = this.left + (this.right - this.left) * this.position.value();
        canvas.line(this.left, this.y, this.right, this.y, Palette.alpha(Palette.IVORY, RAIL_ALPHA * strength),
                RAIL_WIDTH);
        canvas.line(this.left, this.y, at, this.y, Palette.alpha(Palette.GOLD, FILL_ALPHA * strength), FILL_WIDTH);
        paintTicks(canvas, strength);
        paintThumb(canvas, at, strength);
        Color ends = Palette.alpha(Palette.IVORY, END_ALPHA * strength);
        canvas.text(this.minimumText, Type.FIGURE_TINY, ends, this.left - END_GAP, this.y + END_DROP, Canvas.RIGHT);
        canvas.text(this.maximumText, Type.FIGURE_TINY, ends, this.right + END_GAP, this.y + END_DROP, Canvas.LEFT);
    }

    @Override
    protected void pressed(double px, double py) {
        super.pressed(px, py);
        change(valueAt(px), false);
    }

    @Override
    protected void dragged(double px, double py) {
        change(valueAt(px), true);
    }

    /**
     * Turning the wheel away from the user raises the value. A touch pad
     * reports many small turns; they are added up until they make a step.
     */
    @Override
    protected boolean wheelTurned(double notches) {
        this.wheel -= notches;
        int steps = (int) this.wheel;
        this.wheel -= steps;
        step(steps);
        return true;
    }

    private void paintTicks(Canvas canvas, double strength) {
        for (int i = 0; i <= TICKS; i++) {
            double x = this.left + (this.right - this.left) * i / TICKS;
            double length = MINOR_LENGTH;
            double alpha = MINOR_ALPHA;
            if (i % MAJOR_EVERY == 0) {
                length = MAJOR_LENGTH;
                alpha = MAJOR_ALPHA;
            }
            canvas.line(x, this.y + TICK_GAP, x, this.y + TICK_GAP + length,
                    Palette.alpha(Palette.IVORY, alpha * strength), 1.0);
        }
    }

    private void paintThumb(Canvas canvas, double at, double strength) {
        double radius = THUMB_RADIUS + THUMB_GROWTH * warmth() - THUMB_SINK * depth();
        Color body = Palette.mix(Palette.THUMB, Palette.WARM_WHITE, warmth() / 2.0);
        canvas.diamond(at, this.y, radius, Palette.alpha(body, strength));
        canvas.diamond(at, this.y, CORE_RADIUS, Palette.alpha(Palette.THUMB_CORE, strength));
    }

    private void change(int newValue, boolean follow) {
        if (newValue != this.value) {
            this.value = newValue;
            if (follow) {
                this.position.jumpTo(fractionOf(newValue));
            }
            else {
                this.position.setTarget(fractionOf(newValue));
            }
            this.onChange.accept(newValue);
        }
    }

    private int valueAt(double px) {
        double fraction = (px - this.left) / (this.right - this.left);
        return clamp((int) Math.round(this.minimum + fraction * (this.maximum - this.minimum)));
    }

    private double fractionOf(int ofValue) {
        return (double) (ofValue - this.minimum) / (this.maximum - this.minimum);
    }

    private int clamp(int candidate) {
        return Math.max(this.minimum, Math.min(this.maximum, candidate));
    }
}
