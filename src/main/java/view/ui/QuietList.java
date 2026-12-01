package view.ui;

import java.awt.Color;
import java.awt.LinearGradientPaint;
import java.awt.geom.Rectangle2D;
import java.util.function.IntConsumer;

/**
 * A list without a box: rows of text, one of them chosen. A small gold
 * diamond and a faint wash of light mark the chosen row and glide to the next
 * one; a row under the pointer warms. When there are more rows than fit, the
 * list scrolls smoothly and a thin indicator at its right edge shows where it
 * is. Rows fade out as they pass the top and the bottom.
 *
 * <p>The list knows nothing about what a row says; a {@link RowPainter} sets
 * each one.
 */
public final class QuietList extends Control {
    private static final double MARKER_INSET = 16.0;
    private static final double MARKER_RADIUS = 4.5;
    private static final double MARKER_ALPHA = 0.95;
    private static final double WASH_ALPHA = 0.085;
    private static final double WARM_WASH_ALPHA = 0.04;
    private static final float[] WASH_STOPS = {0f, 0.6f, 1f};
    private static final double WASH_MIDDLE = 0.6;
    private static final double INDICATOR_GAP = 14.0;
    private static final double TRACK_ALPHA = 0.12;
    private static final double THUMB_ALPHA = 0.5;
    private static final double THUMB_WIDTH = 1.6;
    private static final double THUMB_MINIMUM = 28.0;

    private final double x;
    private final double y;
    private final double width;
    private final double height;
    private final double rowHeight;
    private final Transition scroll;
    private final Transition marker;
    private RowPainter rowPainter = (canvas, index, bounds, light, alpha) -> { };
    private IntConsumer onSelect = index -> { };
    private int rowCount;
    private int selected;
    private int warmRow = -1;

    /**
     * Creates an empty list.
     *
     * @param animator the animator of the screen
     * @param x the left edge
     * @param y the top edge
     * @param width the width of the rows
     * @param height the height of the part that shows rows
     * @param rowHeight the height of one row
     */
    public QuietList(Animator animator, double x, double y, double width, double height, double rowHeight) {
        super(animator);
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.rowHeight = rowHeight;
        this.scroll = animator.transition(0.0, Animator.FADE_MILLIS);
        this.marker = animator.transition(0.0, Animator.FADE_MILLIS);
    }

    /** Sets one row of a {@link QuietList}. */
    public interface RowPainter {

        /**
         * Paints a row.
         *
         * @param canvas the painter
         * @param index the position of the row, from 0
         * @param bounds where the row is, in design units
         * @param light how bright the row is, from 0 (at rest) to 1 (chosen,
         *        or under the pointer)
         * @param alpha how visible the row is, from 0 to 1; rows fade out at
         *        the top and bottom of the list
         */
        void paintRow(Canvas canvas, int index, Rectangle2D bounds, double light, double alpha);
    }

    /**
     * Sets what paints the rows.
     *
     * @param painter the painter of a row
     */
    public void setRowPainter(RowPainter painter) {
        this.rowPainter = painter;
    }

    /**
     * Sets what happens when the user chooses another row.
     *
     * @param listener is given the position of the newly chosen row
     */
    public void onSelect(IntConsumer listener) {
        this.onSelect = listener;
    }

    /**
     * Sets how many rows the list has. The chosen row stays the same by
     * position, or becomes the last one if there are now fewer rows.
     *
     * @param count the number of rows
     */
    public void setRowCount(int count) {
        this.rowCount = Math.max(0, count);
        this.selected = Math.max(0, Math.min(this.selected, this.rowCount - 1));
        this.marker.jumpTo(this.selected);
        this.scroll.jumpTo(clampScroll(this.scroll.getTarget()));
        reveal(this.selected, false);
    }

    public int getRowCount() {
        return this.rowCount;
    }

    /**
     * Returns the position of the chosen row, from 0.
     */
    public int getSelected() {
        return this.selected;
    }

    /**
     * Chooses a row without telling the listener and without any movement,
     * to show a choice that was made elsewhere.
     *
     * @param index the position of the row, from 0; brought into range
     */
    public void setSelected(int index) {
        this.selected = Math.max(0, Math.min(index, this.rowCount - 1));
        this.marker.jumpTo(this.selected);
        reveal(this.selected, false);
    }

    /**
     * Chooses the row a number of places further down, or up for a negative
     * number, stopping at the first and the last row. The list scrolls so
     * that the chosen row can be seen, and the listener is told if the choice
     * changed.
     *
     * @param places how many places to move
     */
    public void moveSelection(int places) {
        select(this.selected + places);
    }

    /**
     * Chooses a row as a click does, and tells the listener if the choice
     * changed.
     *
     * @param index the position of the row, from 0; brought into range
     */
    public void select(int index) {
        int target = Math.max(0, Math.min(index, this.rowCount - 1));
        if (this.rowCount > 0 && target != this.selected) {
            this.selected = target;
            this.marker.setTarget(target);
            reveal(target, true);
            this.onSelect.accept(target);
        }
    }

    /**
     * Scrolls the list without changing the chosen row, as the mouse wheel
     * does.
     *
     * @param rows how many rows to scroll; positive is towards the end
     */
    public void scrollBy(double rows) {
        this.scroll.setTarget(clampScroll(this.scroll.getTarget() + rows * this.rowHeight));
    }

    /**
     * Returns how many whole rows the list shows at once, which is how far
     * Page Up and Page Down move.
     */
    public int pageSize() {
        return Math.max(1, (int) Math.floor(this.height / this.rowHeight));
    }

    /**
     * Returns the middle of a row as it is placed now, for a tool that
     * clicks on it.
     *
     * @param index the position of the row, from 0
     * @return the height of the row's middle in design units
     */
    public double middleOf(int index) {
        return this.y + (index + 1.0 / 2.0) * this.rowHeight - this.scroll.getTarget();
    }

    @Override
    public boolean contains(double px, double py) {
        return rowAt(px, py) >= 0;
    }

    @Override
    public void paint(Canvas canvas) {
        double offset = this.scroll.value();
        Rectangle2D view = new Rectangle2D.Double(this.x, this.y, this.width, this.height);
        canvas.withClip(view, () -> paintRows(canvas, offset));
        paintIndicator(canvas, offset);
    }

    @Override
    protected void pointerMoved(double px, double py) {
        super.pointerMoved(px, py);
        this.warmRow = rowAt(px, py);
    }

    @Override
    protected void pointerLeft() {
        super.pointerLeft();
        this.warmRow = -1;
    }

    @Override
    protected void released(double px, double py, boolean inside) {
        super.released(px, py, inside);
        int row = rowAt(px, py);
        if (inside && row >= 0) {
            select(row);
        }
    }

    @Override
    protected boolean wheelTurned(double notches) {
        scrollBy(notches);
        return true;
    }

    private void paintRows(Canvas canvas, double offset) {
        double markerRow = this.marker.value();
        double strength = strength();
        if (this.rowCount > 0) {
            paintMarker(canvas, this.y + markerRow * this.rowHeight - offset, strength);
        }
        int first = Math.max(0, (int) Math.floor(offset / this.rowHeight));
        int last = Math.min(this.rowCount - 1, (int) Math.floor((offset + this.height) / this.rowHeight));
        for (int i = first; i <= last; i++) {
            double top = this.y + i * this.rowHeight - offset;
            Rectangle2D bounds = new Rectangle2D.Double(this.x, top, this.width, this.rowHeight);
            double light = Math.max(0.0, 1.0 - Math.abs(i - markerRow));
            if (i == this.warmRow) {
                light = Math.max(light, warmth());
                canvas.fill(bounds, wash(WARM_WASH_ALPHA * warmth() * strength));
            }
            this.rowPainter.paintRow(canvas, i, bounds, light, visibility(top) * strength);
        }
    }

    /** The chosen row: a wash of gold light that dies away to the right, and a diamond. */
    private void paintMarker(Canvas canvas, double top, double strength) {
        double alpha = visibility(top) * strength;
        canvas.fill(new Rectangle2D.Double(this.x, top, this.width, this.rowHeight), wash(WASH_ALPHA * alpha));
        canvas.diamond(this.x + MARKER_INSET, top + this.rowHeight / 2.0, MARKER_RADIUS,
                Palette.alpha(Palette.GOLD, MARKER_ALPHA * alpha));
    }

    private LinearGradientPaint wash(double alpha) {
        return new LinearGradientPaint((float) this.x, 0f, (float) (this.x + this.width), 0f, WASH_STOPS,
                new Color[] {
                    Palette.alpha(Palette.GOLD, alpha),
                    Palette.alpha(Palette.GOLD, alpha * WASH_MIDDLE),
                    Palette.alpha(Palette.GOLD, 0.0)});
    }

    /** A hairline for the whole list and a brighter stretch for the part on show. */
    private void paintIndicator(Canvas canvas, double offset) {
        double content = this.rowCount * this.rowHeight;
        if (content > this.height) {
            double strength = strength();
            double trackX = this.x + this.width + INDICATOR_GAP;
            canvas.line(trackX, this.y, trackX, this.y + this.height,
                    Palette.alpha(Palette.IVORY, TRACK_ALPHA * strength), 1.0);
            double length = Math.max(THUMB_MINIMUM, this.height * this.height / content);
            double travel = this.height - length;
            double top = this.y + travel * offset / (content - this.height);
            canvas.line(trackX, top, trackX, top + length, Palette.alpha(Palette.GOLD, THUMB_ALPHA * strength),
                    THUMB_WIDTH);
        }
    }

    /** Returns how much of a row is inside the list, from 0 to 1. */
    private double visibility(double top) {
        double inside = Math.min(top + this.rowHeight, this.y + this.height) - Math.max(top, this.y);
        return Math.max(0.0, Math.min(1.0, inside / this.rowHeight));
    }

    private void reveal(int index, boolean eased) {
        double top = index * this.rowHeight;
        double target = this.scroll.getTarget();
        if (top < target) {
            target = top;
        }
        else if (top + this.rowHeight > target + this.height) {
            target = top + this.rowHeight - this.height;
        }
        target = clampScroll(target);
        if (eased) {
            this.scroll.setTarget(target);
        }
        else {
            this.scroll.jumpTo(target);
        }
    }

    private double clampScroll(double offset) {
        double most = Math.max(0.0, this.rowCount * this.rowHeight - this.height);
        return Math.max(0.0, Math.min(most, offset));
    }

    private int rowAt(double px, double py) {
        int row = -1;
        if (px >= this.x && px <= this.x + this.width && py >= this.y && py < this.y + this.height) {
            int index = (int) Math.floor((py - this.y + this.scroll.value()) / this.rowHeight);
            if (index >= 0 && index < this.rowCount) {
                row = index;
            }
        }
        return row;
    }
}
