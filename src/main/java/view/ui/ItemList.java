package view.ui;

import java.awt.Color;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * A vertical choice in the manner of the main menu of the design study: each
 * item is a word in wide-set capitals with a remark in italics beside it, and
 * a small gold diamond stands before the chosen one. The chosen item is
 * bright and the others are quiet; an item under the pointer warms.
 */
public final class ItemList extends Control {
    private static final double DIAMOND_BACK = 28.0;
    private static final double DIAMOND_RISE = 0.275;
    private static final double DIAMOND_RADIUS = 0.125;
    private static final double DIAMOND_ALPHA = 0.95;
    private static final double NOTE_GAP = 1.05;
    private static final double NOTE_RISE = 3.0;
    private static final double REST_ALPHA = 0.66;
    private static final double LIT_ALPHA = 0.98;
    private static final double HOVER_LIFT = 0.16;
    private static final double NOTE_REST_ALPHA = 0.34;
    private static final double NOTE_LIT_ALPHA = 0.62;
    private static final double ROW_ABOVE = 0.62;
    private static final double REACH_LEFT = 44.0;
    private static final double REACH_RIGHT = 24.0;

    private final Animator animator;
    private final double x;
    private final double firstBaseline;
    private final double pitch;
    private final Font itemFont;
    private final Font noteFont;
    private final boolean pointerChooses;
    private final List<String> labels = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private final List<Transition> lit = new ArrayList<>();
    private final List<Transition> warm = new ArrayList<>();
    private IntConsumer onChoose = index -> { };
    private IntConsumer onActivate = index -> { };
    private int chosen;

    /**
     * Creates an empty choice.
     *
     * @param animator the animator of the screen
     * @param x where the words start
     * @param firstBaseline the baseline of the first item
     * @param pitch the distance from one baseline to the next
     * @param itemFont the font of the words
     * @param noteFont the font of the remarks
     * @param pointerChooses true if merely pointing at an item chooses it, as
     *        on a menu; false if an item is chosen by a click
     */
    public ItemList(Animator animator, double x, double firstBaseline, double pitch, Font itemFont, Font noteFont,
                    boolean pointerChooses) {
        super(animator);
        this.animator = animator;
        this.x = x;
        this.firstBaseline = firstBaseline;
        this.pitch = pitch;
        this.itemFont = itemFont;
        this.noteFont = noteFont;
        this.pointerChooses = pointerChooses;
    }

    /**
     * Replaces the items. The chosen item stays the same by position, or
     * becomes the last one if there are now fewer items.
     *
     * @param newLabels the words of the items, in capitals, top to bottom
     */
    public void setItems(List<String> newLabels) {
        this.labels.clear();
        this.labels.addAll(newLabels);
        while (this.notes.size() < this.labels.size()) {
            this.notes.add("");
            this.lit.add(this.animator.transition(0.0, Animator.FADE_MILLIS));
            this.warm.add(this.animator.transition(0.0, Animator.HOVER_MILLIS));
        }
        this.chosen = Math.max(0, Math.min(this.chosen, this.labels.size() - 1));
        light();
    }

    /**
     * Sets the remark beside an item.
     *
     * @param index the position of the item, from 0
     * @param note the remark; empty for none
     */
    public void setNote(int index, String note) {
        if (index >= 0 && index < this.notes.size()) {
            this.notes.set(index, note);
        }
    }

    /**
     * Returns the remark beside an item.
     *
     * @param index the position of the item, from 0
     * @return the remark; empty if there is none
     */
    public String getNote(int index) {
        return this.notes.get(index);
    }

    public int getItemCount() {
        return this.labels.size();
    }

    /**
     * Returns the position of the chosen item, from 0.
     */
    public int getChosen() {
        return this.chosen;
    }

    /**
     * Chooses an item without telling the listener, to show a choice that was
     * made elsewhere.
     *
     * @param index the position of the item, from 0; brought into range
     */
    public void setChosen(int index) {
        this.chosen = Math.max(0, Math.min(index, this.labels.size() - 1));
        light();
    }

    /**
     * Chooses the item a number of places further down, or up for a negative
     * number, going round from the last item to the first and back. The
     * listener is told.
     *
     * @param places how many places to move
     */
    public void moveChoice(int places) {
        if (!this.labels.isEmpty()) {
            choose(Math.floorMod(this.chosen + places, this.labels.size()));
        }
    }

    /**
     * Sets what happens when the user chooses another item.
     *
     * @param listener is given the position of the newly chosen item
     */
    public void onChoose(IntConsumer listener) {
        this.onChoose = listener;
    }

    /**
     * Sets what happens when the user clicks an item.
     *
     * @param listener is given the position of the clicked item
     */
    public void onActivate(IntConsumer listener) {
        this.onActivate = listener;
    }

    /**
     * Returns the baseline of an item, for a screen that sets something
     * beside the list.
     *
     * @param index the position of the item, from 0
     * @return the baseline in design units
     */
    public double baselineOf(int index) {
        return this.firstBaseline + index * this.pitch;
    }

    @Override
    public boolean contains(double px, double py) {
        return itemAt(px, py) >= 0;
    }

    @Override
    public void paint(Canvas canvas) {
        double size = this.itemFont.getSize2D();
        double strength = strength();
        for (int i = 0; i < this.labels.size(); i++) {
            double light = this.lit.get(i).value();
            double warmth = this.warm.get(i).value() * (1.0 - light);
            double baseline = baselineOf(i);
            if (light > 0.0) {
                canvas.diamond(this.x - DIAMOND_BACK, baseline - size * DIAMOND_RISE, size * DIAMOND_RADIUS,
                        Palette.alpha(Palette.GOLD, DIAMOND_ALPHA * light * strength));
            }
            Color ink = Palette.alpha(Palette.mix(Palette.IVORY, Palette.WARM_WHITE, Math.max(light, warmth)),
                    (REST_ALPHA + (LIT_ALPHA - REST_ALPHA) * light + HOVER_LIFT * warmth) * strength);
            double width = canvas.text(this.labels.get(i), this.itemFont, ink, this.x, baseline, Canvas.LEFT);
            double noteAlpha = NOTE_REST_ALPHA + (NOTE_LIT_ALPHA - NOTE_REST_ALPHA) * Math.max(light, warmth);
            canvas.text(this.notes.get(i), this.noteFont, Palette.alpha(Palette.IVORY, noteAlpha * strength),
                    this.x + width + size * NOTE_GAP, baseline - NOTE_RISE, Canvas.LEFT);
        }
    }

    @Override
    protected void pointerMoved(double px, double py) {
        super.pointerMoved(px, py);
        int index = itemAt(px, py);
        for (int i = 0; i < this.warm.size(); i++) {
            double target = 0.0;
            if (i == index) {
                target = 1.0;
            }
            this.warm.get(i).setTarget(target);
        }
        if (this.pointerChooses && index >= 0) {
            choose(index);
        }
    }

    @Override
    protected void pointerLeft() {
        super.pointerLeft();
        for (Transition transition : this.warm) {
            transition.setTarget(0.0);
        }
    }

    @Override
    protected void released(double px, double py, boolean inside) {
        super.released(px, py, inside);
        int index = itemAt(px, py);
        if (inside && index >= 0) {
            choose(index);
            this.onActivate.accept(index);
        }
    }

    private void choose(int index) {
        if (index != this.chosen) {
            this.chosen = index;
            light();
            this.onChoose.accept(index);
        }
    }

    private void light() {
        for (int i = 0; i < this.lit.size(); i++) {
            double target = 0.0;
            if (i == this.chosen) {
                target = 1.0;
            }
            this.lit.get(i).setTarget(target);
        }
    }

    /** Returns the item whose row and words the point is on, or -1. */
    private int itemAt(double px, double py) {
        int found = -1;
        for (int i = 0; i < this.labels.size() && found < 0; i++) {
            double baseline = baselineOf(i);
            double top = baseline - this.pitch * ROW_ABOVE;
            double right = this.x + Type.width(this.labels.get(i), this.itemFont) + REACH_RIGHT;
            if (!this.notes.get(i).isEmpty()) {
                right += this.itemFont.getSize2D() * NOTE_GAP + Type.width(this.notes.get(i), this.noteFont);
            }
            if (py >= top && py < top + this.pitch && px >= this.x - REACH_LEFT && px <= right) {
                found = i;
            }
        }
        return found;
    }
}
