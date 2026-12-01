package view.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

import javax.swing.Timer;

/**
 * Keeps one screen repainting while any of its {@link Transition}s is moving,
 * and lets it rest otherwise: there is no timer running behind a still
 * picture.
 */
public final class Animator {

    /** How long a control takes to warm or cool under the pointer. */
    public static final int HOVER_MILLIS = 150;

    /** How long a control takes to sink when pressed and to rise again. */
    public static final int PRESS_MILLIS = 120;

    /** How long something takes to fade in or out, or to slide to a new place. */
    public static final int FADE_MILLIS = 180;

    private static final int FRAME_MILLIS = 16;

    private final List<Transition> transitions = new ArrayList<>();
    private final Runnable repaint;
    private final Timer timer;
    private LongSupplier clock = System::nanoTime;

    /**
     * Creates an animator.
     *
     * @param repaint what to run for every frame while something is moving
     */
    public Animator(Runnable repaint) {
        this.repaint = repaint;
        this.timer = new Timer(FRAME_MILLIS, event -> frame());
        this.timer.setCoalesce(true);
    }

    /**
     * Creates a transition that this animator drives.
     *
     * @param initial the value to start at
     * @param millis how long a move takes
     * @return the transition, at rest
     */
    public Transition transition(double initial, int millis) {
        Transition transition = new Transition(this, initial, millis);
        this.transitions.add(transition);
        return transition;
    }

    /**
     * Brings every transition to its target at once. A tool that paints a
     * screen into a picture calls this so that the picture shows the settled
     * state.
     */
    public void settle() {
        for (Transition transition : this.transitions) {
            transition.jumpTo(transition.getTarget());
        }
        this.timer.stop();
    }

    /**
     * Replaces the clock that the transitions read, in nanoseconds. Tests use
     * this to move time by hand.
     *
     * @param clock the new source of the time
     */
    public void setClock(LongSupplier clock) {
        this.clock = clock;
    }

    /**
     * Returns whether any transition is still moving.
     */
    public boolean isRunning() {
        boolean running = false;
        for (Transition transition : this.transitions) {
            running = transition.isRunning() || running;
        }
        return running;
    }

    long now() {
        return this.clock.getAsLong();
    }

    void wake() {
        this.repaint.run();
        if (!this.timer.isRunning()) {
            this.timer.start();
        }
    }

    private void frame() {
        this.repaint.run();
        if (!isRunning()) {
            this.timer.stop();
        }
    }
}
