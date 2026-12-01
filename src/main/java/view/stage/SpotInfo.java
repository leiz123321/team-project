package view.stage;

/**
 * Everything the manifest records about one chip spot: where its five columns
 * stand in the world and in the frame. Arrays returned by the getters are
 * shared and must not be modified.
 */
public final class SpotInfo {
    private static final int PAIR = 2;

    private final String id;
    private final int index;
    private final double[] anchor;
    private final int[] bounds;
    private final double[] columnPositions;
    private final double[] columnBases;

    SpotInfo(Manifest manifest, String id, int index, String[] denominations) {
        String prefix = "spot." + id + ".";
        this.id = id;
        this.index = index;
        this.anchor = manifest.numbers(prefix + "anchor", PAIR);
        this.bounds = manifest.rectangle(prefix + "bounds");
        this.columnPositions = new double[PAIR * denominations.length];
        this.columnBases = new double[PAIR * denominations.length];
        for (int column = 0; column < denominations.length; column++) {
            String key = "chips." + id + "." + denominations[column] + ".";
            double[] position = manifest.numbers(key + "position", PAIR);
            double[] base = manifest.numbers(key + "base", PAIR);
            this.columnPositions[PAIR * column] = position[0];
            this.columnPositions[PAIR * column + 1] = position[1];
            this.columnBases[PAIR * column] = base[0];
            this.columnBases[PAIR * column + 1] = base[1];
        }
    }

    /**
     * The spot id as the manifest spells it, for example {@code player_stack}.
     *
     * @return the id
     */
    public String id() {
        return this.id;
    }

    /**
     * Position of the spot in {@code spot.ids}; equals the ordinal of the
     * matching {@link Stage.Spot}.
     *
     * @return the index
     */
    public int index() {
        return this.index;
    }

    /**
     * Pixel position of the spot's origin on the felt, for HUD figures.
     *
     * @return x, y
     */
    public double[] anchor() {
        return this.anchor;
    }

    /**
     * Frame rectangle that contains every chip sprite of the spot.
     *
     * @return x, y, width, height
     */
    public int[] bounds() {
        return this.bounds;
    }

    /**
     * World x of a column's centre.
     *
     * @param column the column index in denomination order
     * @return x in metres
     */
    public double columnX(int column) {
        return this.columnPositions[PAIR * column];
    }

    /**
     * World z of a column's centre.
     *
     * @param column the column index in denomination order
     * @return z in metres
     */
    public double columnZ(int column) {
        return this.columnPositions[PAIR * column + 1];
    }

    /**
     * Pixel x of the centre of a column's base on the felt.
     *
     * @param column the column index in denomination order
     * @return frame x
     */
    public double baseX(int column) {
        return this.columnBases[PAIR * column];
    }

    /**
     * Pixel y of the centre of a column's base on the felt.
     *
     * @param column the column index in denomination order
     * @return frame y
     */
    public double baseY(int column) {
        return this.columnBases[PAIR * column + 1];
    }
}
