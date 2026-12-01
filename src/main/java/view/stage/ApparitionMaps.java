package view.stage;

/**
 * Everything the apparition of one card is made from, decoded once and kept
 * while the card is in play: the figure mask and the relief exactly as the 3D
 * runtime builds them (the pack's {@code apparition/<id>_mask.png} and
 * {@code _relief.png}), the face artwork with its mip chain, and what the
 * renderer derives from them:
 * <ul>
 * <li>the mip chain of the mask (the runtime samples it trilinearly);</li>
 * <li>the heights of the runtime's shell: a grid of 132 x 184 cells whose
 *     vertices take their height from the relief, each cell cut into two
 *     triangles; that piecewise linear surface is the body the rays meet;</li>
 * <li>block maxima of those heights, to bound the march of a ray;</li>
 * <li>a coarse map of where the image holds anything at all, to skip empty pixels;</li>
 * <li>the luminance of the artwork, for the tooled relief and the echo.</li>
 * </ul>
 * Rows of every map run from the top of the card down; texture coordinate v
 * runs from the bottom up, as in the runtime.
 */
public final class ApparitionMaps {
    /** Cells of the runtime's shell grid across the image (PlaneGeometry(w, h, 132, 184) in src/mirage.js). */
    public static final int SHELL_COLUMNS = 132;
    /** Cells of the runtime's shell grid up the image. */
    public static final int SHELL_ROWS = 184;
    /** Values per texel of {@link #relief()}: normal x, normal y, height, pane. */
    public static final int RELIEF_CHANNELS = 4;
    /** Values per texel of a mask level: figure, wide aura, lettering region. */
    public static final int MASK_CHANNELS = 3;
    /** Side of a block of the content map, in mask texels. */
    static final int CONTENT_BLOCK = 8;
    /** Largest dilation of the content map, in blocks. */
    static final int CONTENT_REACH = 3;

    /**
     * The steepest a view ray may run against the image plane for the reach
     * map to hold: sideways and upward travel per unit of depth. The game
     * camera stays well inside (about 0.45 and 0.9).
     */
    static final double REACH_ACROSS = 0.55;
    /** Upward travel per unit of depth the reach map allows for. */
    static final double REACH_UP = 1.05;

    private static final int SHELL_STRIDE = SHELL_COLUMNS + 1;
    private static final int RELIEF_HEIGHT = 2;
    private static final int RELIEF_PANE = 3;
    private static final float HALF = 0.5f;
    private static final float LUMA_RED = 0.2126f;
    private static final float LUMA_GREEN = 0.7152f;
    private static final float LUMA_BLUE = 0.0722f;
    private static final int RGB = 3;

    private final String cardId;
    private final int width;
    private final int height;
    private final float[][] maskLevels;
    private final int[] maskWidths;
    private final int[] maskHeights;
    private final float[] relief;
    private final float[] shell;
    private final float shellPeak;
    private final float[] cellPeaks;
    private final float[] reach;
    private final byte[] approach;
    private final boolean[][] content;
    private final boolean[][] solid;
    private final int contentColumns;
    private final int contentRows;
    private final float[] paper;
    private final FaceTexture art;
    private final float[][] luminance;

    /**
     * Decodes the maps of one card.
     *
     * @param cardId the face id
     * @param width width of the mask and the relief in texels
     * @param height their height in texels
     * @param mask {@code width * height * 3} raw samples: figure, wide aura, lettering region
     * @param reliefSamples {@code width * height * 4} raw samples: normal x, normal y, height, pane
     * @param paper the paper colour the lettering key measures against, three values 0..1
     * @param art the face artwork
     * @param depth thickness of the body at relief height 1 as a fraction of the image width
     * @param back depth of the back shell relative to the front shell
     */
    ApparitionMaps(String cardId, int width, int height, byte[] mask, byte[] reliefSamples, double[] paper,
                   FaceTexture art, double depth, double back) {
        if (mask.length != width * height * MASK_CHANNELS || reliefSamples.length != width * height * RELIEF_CHANNELS) {
            throw new IllegalArgumentException("apparition maps of " + cardId + " do not match " + width + " x "
                    + height);
        }
        this.cardId = cardId;
        this.width = width;
        this.height = height;
        this.paper = new float[] {(float) paper[0], (float) paper[1], (float) paper[2]};
        this.art = art;

        float[] unit = ColorMath.unitTable8();
        int count = 1;
        for (int w = width, h = height; w > 1 || h > 1; w = Math.max(1, w >> 1), h = Math.max(1, h >> 1)) {
            count++;
        }
        this.maskLevels = new float[count][];
        this.maskWidths = new int[count];
        this.maskHeights = new int[count];
        float[] base = new float[mask.length];
        for (int i = 0; i < mask.length; i++) {
            base[i] = unit[mask[i] & ColorMath.MAX_8];
        }
        this.maskLevels[0] = base;
        this.maskWidths[0] = width;
        this.maskHeights[0] = height;
        for (int level = 1; level < count; level++) {
            int w = this.maskWidths[level - 1];
            int h = this.maskHeights[level - 1];
            this.maskWidths[level] = Math.max(1, w >> 1);
            this.maskHeights[level] = Math.max(1, h >> 1);
            this.maskLevels[level] = FaceTexture.halve(this.maskLevels[level - 1], w, h, this.maskWidths[level],
                    this.maskHeights[level]);
        }

        this.relief = new float[reliefSamples.length];
        for (int i = 0; i < reliefSamples.length; i += RELIEF_CHANNELS) {
            // The normal is stored as 0..255 for -1..1; height and pane as 0..255 for 0..1.
            this.relief[i] = unit[reliefSamples[i] & ColorMath.MAX_8] * 2f - 1f;
            this.relief[i + 1] = unit[reliefSamples[i + 1] & ColorMath.MAX_8] * 2f - 1f;
            this.relief[i + RELIEF_HEIGHT] = unit[reliefSamples[i + RELIEF_HEIGHT] & ColorMath.MAX_8];
            this.relief[i + RELIEF_PANE] = unit[reliefSamples[i + RELIEF_PANE] & ColorMath.MAX_8];
        }

        this.shell = new float[SHELL_STRIDE * (SHELL_ROWS + 1)];
        float peak = 0f;
        for (int row = 0; row <= SHELL_ROWS; row++) {
            for (int column = 0; column <= SHELL_COLUMNS; column++) {
                // The vertex shader reads the relief at the vertex's own texture coordinate, bilinearly.
                float h = reliefHeight(column / (float) SHELL_COLUMNS, 1f - row / (float) SHELL_ROWS);
                this.shell[row * SHELL_STRIDE + column] = h;
                peak = Math.max(peak, h);
            }
        }
        this.shellPeak = peak;

        this.cellPeaks = new float[SHELL_COLUMNS * SHELL_ROWS];
        for (int row = 0; row < SHELL_ROWS; row++) {
            for (int column = 0; column < SHELL_COLUMNS; column++) {
                int a = row * SHELL_STRIDE + column;
                this.cellPeaks[row * SHELL_COLUMNS + column] = Math.max(Math.max(this.shell[a], this.shell[a + 1]),
                        Math.max(this.shell[a + SHELL_STRIDE], this.shell[a + SHELL_STRIDE + 1]));
            }
        }
        this.reach = buildReach(depth, back);
        this.approach = buildApproach(depth);

        this.contentColumns = (width + CONTENT_BLOCK - 1) / CONTENT_BLOCK;
        this.contentRows = (height + CONTENT_BLOCK - 1) / CONTENT_BLOCK;
        this.content = buildContent(mask, reliefSamples, true);
        this.solid = buildContent(mask, reliefSamples, false);

        this.luminance = new float[art.levelCount()][];
        for (int level = 0; level < art.levelCount(); level++) {
            float[] rgb = art.level(level);
            float[] luma = new float[rgb.length / RGB];
            for (int i = 0; i < luma.length; i++) {
                luma[i] = LUMA_RED * rgb[RGB * i] + LUMA_GREEN * rgb[RGB * i + 1] + LUMA_BLUE * rgb[RGB * i + 2];
            }
            this.luminance[level] = luma;
        }
    }

    /**
     * For every cell of the shell, the largest height a view ray that meets
     * the image plane in that cell can come across: the maximum over the
     * cells its path can pass over. In front of the plane a ray comes from
     * above (the camera looks down on every apparition) and from either
     * side; behind the plane it goes on downward through the back shell.
     */
    private float[] buildReach(double depth, double back) {
        double slab = this.shellPeak * depth;
        int across = (int) Math.ceil(slab * REACH_ACROSS * SHELL_COLUMNS) + 1;
        int above = (int) Math.ceil(slab * this.width / this.height * REACH_UP * SHELL_ROWS) + 1;
        int below = (int) Math.ceil(back * slab * this.width / this.height * REACH_UP * SHELL_ROWS) + 1;
        float[] cells = this.cellPeaks;
        float[] wide = new float[cells.length];
        for (int row = 0; row < SHELL_ROWS; row++) {
            for (int column = 0; column < SHELL_COLUMNS; column++) {
                float most = 0f;
                for (int c = Math.max(0, column - across); c <= Math.min(SHELL_COLUMNS - 1, column + across); c++) {
                    most = Math.max(most, cells[row * SHELL_COLUMNS + c]);
                }
                wide[row * SHELL_COLUMNS + column] = most;
            }
        }
        float[] reached = new float[cells.length];
        for (int row = 0; row < SHELL_ROWS; row++) {
            for (int column = 0; column < SHELL_COLUMNS; column++) {
                float most = 0f;
                // Rows run down the image: what lies above the cell has smaller row numbers.
                for (int r = Math.max(0, row - above); r <= Math.min(SHELL_ROWS - 1, row + below); r++) {
                    most = Math.max(most, wide[r * SHELL_COLUMNS + column]);
                }
                reached[row * SHELL_COLUMNS + column] = most;
            }
        }
        return reached;
    }

    /**
     * For every cell of the shell, how many rows above it a view ray that
     * meets the image plane in that cell can first come near the shell. A
     * ray comes down toward the plane from above; when it passes over the
     * cells k rows above the one in which it meets the plane it is at least
     * (k - 1) rows of image height divided by {@link #REACH_UP} in front of
     * the plane, and it has drifted sideways by no more than
     * {@link #REACH_ACROSS} times that. If the shell is lower than that
     * everywhere there, for this k and every larger one, the ray cannot
     * meet the shell before it is within k rows of its cell.
     */
    private byte[] buildApproach(double depth) {
        double slab = this.shellPeak * depth;
        int across = (int) Math.ceil(slab * REACH_ACROSS * SHELL_COLUMNS) + 1;
        int above = (int) Math.ceil(slab * this.width / this.height * REACH_UP * SHELL_ROWS) + 1;
        // Heights are fractions of the thickness; this is one row of the grid in the same unit of depth.
        double rowDepth = (double) this.height / this.width / (SHELL_ROWS * depth * REACH_UP);
        double columnsPerDepth = depth * REACH_ACROSS * SHELL_COLUMNS;
        byte[] rows = new byte[SHELL_COLUMNS * SHELL_ROWS];
        for (int row = 0; row < SHELL_ROWS; row++) {
            for (int column = 0; column < SHELL_COLUMNS; column++) {
                int first = 0;
                for (int k = Math.min(above, row); k >= 1 && first == 0; k--) {
                    // The lowest a ray can be over the cells k rows up, and the furthest it can have drifted.
                    double lowest = (k - 1) * rowDepth;
                    int drift = Math.min(across, (int) Math.ceil(k * rowDepth * columnsPerDepth) + 1);
                    int base = (row - k) * SHELL_COLUMNS;
                    for (int c = Math.max(0, column - drift); c <= Math.min(SHELL_COLUMNS - 1, column + drift); c++) {
                        if (this.cellPeaks[base + c] >= lowest) {
                            first = k;
                            break;
                        }
                    }
                }
                rows[row * SHELL_COLUMNS + column] = (byte) first;
            }
        }
        return rows;
    }

    /**
     * Where the image holds something: per dilation (in blocks) a map of the
     * blocks with figure, lettering or pane, and, if asked for, also those
     * with nothing but aura.
     */
    private boolean[][] buildContent(byte[] mask, byte[] reliefSamples, boolean withAura) {
        boolean[][] maps = new boolean[CONTENT_REACH + 1][this.contentColumns * this.contentRows];
        for (int y = 0; y < this.height; y++) {
            for (int x = 0; x < this.width; x++) {
                int p = y * this.width + x;
                if (mask[MASK_CHANNELS * p] != 0 || mask[MASK_CHANNELS * p + 2] != 0
                        || reliefSamples[RELIEF_CHANNELS * p + RELIEF_PANE] != 0
                        || withAura && mask[MASK_CHANNELS * p + 1] != 0) {
                    maps[0][(y / CONTENT_BLOCK) * this.contentColumns + x / CONTENT_BLOCK] = true;
                }
            }
        }
        for (int reach = 1; reach <= CONTENT_REACH; reach++) {
            boolean[] from = maps[reach - 1];
            boolean[] to = maps[reach];
            for (int row = 0; row < this.contentRows; row++) {
                for (int column = 0; column < this.contentColumns; column++) {
                    boolean any = false;
                    for (int r = Math.max(0, row - 1); r <= Math.min(this.contentRows - 1, row + 1) && !any; r++) {
                        for (int c = Math.max(0, column - 1); c <= Math.min(this.contentColumns - 1, column + 1); c++) {
                            any |= from[r * this.contentColumns + c];
                        }
                    }
                    to[row * this.contentColumns + column] = any;
                }
            }
        }
        return maps;
    }

    /** Height of the relief at a texture coordinate: bilinear, clamped to the edge, as the vertex shader reads it. */
    private float reliefHeight(float u, float v) {
        float x = u * this.width - HALF;
        float y = (1f - v) * this.height - HALF;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        float fx = x - x0;
        float fy = y - y0;
        int xa = Math.max(0, Math.min(this.width - 1, x0));
        int xb = Math.max(0, Math.min(this.width - 1, x0 + 1));
        int ya = Math.max(0, Math.min(this.height - 1, y0));
        int yb = Math.max(0, Math.min(this.height - 1, y0 + 1));
        float top = this.relief[RELIEF_CHANNELS * (ya * this.width + xa) + RELIEF_HEIGHT] * (1f - fx)
                + this.relief[RELIEF_CHANNELS * (ya * this.width + xb) + RELIEF_HEIGHT] * fx;
        float bottom = this.relief[RELIEF_CHANNELS * (yb * this.width + xa) + RELIEF_HEIGHT] * (1f - fx)
                + this.relief[RELIEF_CHANNELS * (yb * this.width + xb) + RELIEF_HEIGHT] * fx;
        return top * (1f - fy) + bottom * fy;
    }

    /**
     * The card these maps belong to.
     *
     * @return the face id
     */
    public String cardId() {
        return this.cardId;
    }

    /**
     * Width of the mask and the relief.
     *
     * @return the width in texels
     */
    public int width() {
        return this.width;
    }

    /**
     * Height of the mask and the relief.
     *
     * @return the height in texels
     */
    public int height() {
        return this.height;
    }

    /**
     * Number of mip levels of the mask.
     *
     * @return the level count
     */
    public int maskLevelCount() {
        return this.maskLevels.length;
    }

    /**
     * A mip level of the mask: figure, wide aura and lettering region, 0..1.
     *
     * @param level the level, 0 for the map itself
     * @return three values per texel, row 0 = top; shared, do not modify
     */
    public float[] maskLevel(int level) {
        return this.maskLevels[level];
    }

    /**
     * Width of a mip level of the mask.
     *
     * @param level the level
     * @return the width in texels
     */
    public int maskWidth(int level) {
        return this.maskWidths[level];
    }

    /**
     * Height of a mip level of the mask.
     *
     * @param level the level
     * @return the height in texels
     */
    public int maskHeight(int level) {
        return this.maskHeights[level];
    }

    /**
     * The relief: surface normal x and y (-1..1), height (0..1 of the full
     * thickness) and open-air pane (0..1).
     *
     * @return four values per texel, row 0 = top; shared, do not modify
     */
    public float[] relief() {
        return this.relief;
    }

    /**
     * The heights of the shell's vertices, {@code (SHELL_COLUMNS + 1) x (SHELL_ROWS + 1)}
     * values, row 0 = top of the image.
     *
     * @return the shared array; do not modify
     */
    public float[] shell() {
        return this.shell;
    }

    /**
     * The largest height in every cell of the shell, {@code SHELL_COLUMNS x SHELL_ROWS}
     * values, row 0 = top of the image.
     *
     * @return the shared array; do not modify
     */
    public float[] shellCells() {
        return this.cellPeaks;
    }

    /**
     * The largest height of the shell.
     *
     * @return the peak, 0..1 of the full thickness
     */
    public float shellPeak() {
        return this.shellPeak;
    }

    /**
     * The largest shell height a view ray that meets the image plane at a
     * point can come across, provided it runs no steeper against the plane
     * than {@link #REACH_ACROSS} and {@link #REACH_UP}.
     *
     * @param u across the image
     * @param v up the image
     * @return the bound; 0 where the ray can only meet the flat plane
     */
    public float shellReach(double u, double v) {
        int column = (int) (u * SHELL_COLUMNS);
        int row = (int) ((1 - v) * SHELL_ROWS);
        column = column < 0 ? 0 : Math.min(column, SHELL_COLUMNS - 1);
        row = row < 0 ? 0 : Math.min(row, SHELL_ROWS - 1);
        return this.reach[row * SHELL_COLUMNS + column];
    }

    /**
     * How many rows above the cell in which it meets the image plane a view
     * ray can first come near the shell, under the same condition as
     * {@link #shellReach}.
     *
     * @param u across the image, where the ray meets the plane
     * @param v up the image
     * @return the number of rows of the shell's grid
     */
    public int shellApproach(double u, double v) {
        int column = (int) (u * SHELL_COLUMNS);
        int row = (int) ((1 - v) * SHELL_ROWS);
        column = column < 0 ? 0 : Math.min(column, SHELL_COLUMNS - 1);
        row = row < 0 ? 0 : Math.min(row, SHELL_ROWS - 1);
        return this.approach[row * SHELL_COLUMNS + column];
    }

    /**
     * Whether the image may hold anything near a point: figure, aura,
     * lettering or pane within {@code reach} blocks of eight texels.
     *
     * @param u across the image
     * @param v up the image
     * @param reach how far around the point to look, 1 to {@link #CONTENT_REACH} blocks
     * @return false only if nothing is there
     */
    public boolean mayHold(double u, double v, int reach) {
        int column = (int) Math.floor(u * this.width / CONTENT_BLOCK);
        int row = (int) Math.floor((1 - v) * this.height / CONTENT_BLOCK);
        if (column < -reach || row < -reach || column >= this.contentColumns + reach
                || row >= this.contentRows + reach) {
            return false;
        }
        column = Math.max(0, Math.min(this.contentColumns - 1, column));
        row = Math.max(0, Math.min(this.contentRows - 1, row));
        return this.content[reach][row * this.contentColumns + column];
    }

    /**
     * Whether the image may hold more than aura near a point: figure,
     * lettering or pane within {@code reach} blocks of eight texels.
     *
     * @param u across the image
     * @param v up the image
     * @param reach how far around the point to look, 1 to {@link #CONTENT_REACH} blocks
     * @return false only if there is at most aura
     */
    public boolean mayHoldBody(double u, double v, int reach) {
        int column = (int) Math.floor(u * this.width / CONTENT_BLOCK);
        int row = (int) Math.floor((1 - v) * this.height / CONTENT_BLOCK);
        if (column < -reach || row < -reach || column >= this.contentColumns + reach
                || row >= this.contentRows + reach) {
            return false;
        }
        column = Math.max(0, Math.min(this.contentColumns - 1, column));
        row = Math.max(0, Math.min(this.contentRows - 1, row));
        return this.solid[reach][row * this.contentColumns + column];
    }

    /**
     * The paper colour of the card, which the lettering key measures against.
     *
     * @return three values, 0..1, in the encoding of the artwork; shared, do not modify
     */
    public float[] paper() {
        return this.paper;
    }

    /**
     * The face artwork with its mip chain.
     *
     * @return the texture
     */
    public FaceTexture art() {
        return this.art;
    }

    /**
     * The luminance of a mip level of the artwork.
     *
     * @param level the level of {@link #art()}
     * @return one value per texel, row 0 = top; shared, do not modify
     */
    public float[] luminance(int level) {
        return this.luminance[level];
    }
}
