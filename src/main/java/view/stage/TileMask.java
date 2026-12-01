package view.stage;

import java.util.Arrays;

/**
 * A coarse map of which parts of the frame need work: the frame is cut into
 * square tiles and a rectangle marks every tile it touches. Passes then visit
 * each marked tile once, however many rectangles overlapped there.
 */
public final class TileMask {
    /** Side of a tile in pixels. */
    public static final int TILE = 16;

    private final int width;
    private final int height;
    private final int columns;
    private final int rows;
    private final boolean[] marked;

    /**
     * Creates an empty mask for a frame.
     *
     * @param width frame width in pixels
     * @param height frame height in pixels
     */
    public TileMask(int width, int height) {
        this.width = width;
        this.height = height;
        this.columns = (width + TILE - 1) / TILE;
        this.rows = (height + TILE - 1) / TILE;
        this.marked = new boolean[this.columns * this.rows];
    }

    /** Unmarks every tile. */
    public void clear() {
        Arrays.fill(this.marked, false);
    }

    /** Marks every tile. */
    public void markAll() {
        Arrays.fill(this.marked, true);
    }

    /**
     * Marks the tiles a rectangle touches. Parts outside the frame are ignored.
     *
     * @param x left column
     * @param y top row
     * @param w width in pixels
     * @param h height in pixels
     */
    public void mark(int x, int y, int w, int h) {
        int x0 = Math.max(0, x);
        int y0 = Math.max(0, y);
        int x1 = Math.min(this.width, x + w);
        int y1 = Math.min(this.height, y + h);
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        int firstColumn = x0 / TILE;
        int lastColumn = (x1 - 1) / TILE;
        for (int row = y0 / TILE; row <= (y1 - 1) / TILE; row++) {
            Arrays.fill(this.marked, row * this.columns + firstColumn, row * this.columns + lastColumn + 1, true);
        }
    }

    /**
     * Marks every tile that another mask marks.
     *
     * @param other a mask of the same frame size
     */
    public void add(TileMask other) {
        for (int i = 0; i < this.marked.length; i++) {
            this.marked[i] |= other.marked[i];
        }
    }

    /**
     * Makes this mask a copy of another one.
     *
     * @param other a mask of the same frame size
     */
    public void copyFrom(TileMask other) {
        System.arraycopy(other.marked, 0, this.marked, 0, this.marked.length);
    }

    /**
     * Number of tile rows.
     *
     * @return the count
     */
    public int rows() {
        return this.rows;
    }

    /**
     * Number of tile columns.
     *
     * @return the count
     */
    public int columns() {
        return this.columns;
    }

    /**
     * Whether a tile is marked.
     *
     * @param row the tile row
     * @param column the tile column
     * @return true if marked
     */
    public boolean isMarked(int row, int column) {
        return this.marked[row * this.columns + column];
    }

    /**
     * Finds the next marked tile of a row.
     *
     * @param row the tile row
     * @param from the first column to look at
     * @return the column of the next marked tile, or the column count if there is none
     */
    public int nextMarked(int row, int from) {
        int base = row * this.columns;
        int column = from;
        while (column < this.columns && !this.marked[base + column]) {
            column++;
        }
        return column;
    }

    /**
     * Finds the end of a run of marked tiles.
     *
     * @param row the tile row
     * @param from a marked column
     * @return the first column after {@code from} that is not marked, or the column count
     */
    public int nextUnmarked(int row, int from) {
        int base = row * this.columns;
        int column = from;
        while (column < this.columns && this.marked[base + column]) {
            column++;
        }
        return column;
    }

    /**
     * Whether no tile is marked.
     *
     * @return true if the mask is empty
     */
    public boolean isEmpty() {
        for (boolean tile : this.marked) {
            if (tile) {
                return false;
            }
        }
        return true;
    }

    /**
     * Number of marked tiles.
     *
     * @return the count
     */
    public int count() {
        int count = 0;
        for (boolean tile : this.marked) {
            if (tile) {
                count++;
            }
        }
        return count;
    }
}
