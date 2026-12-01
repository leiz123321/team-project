package view.stage;

/**
 * A rectangle of decoded scene-linear RGB, used as the source a moving card
 * is resampled from (a settled card sprite, or the top of the deck in the
 * plate).
 */
public final class Patch {
    /** Samples per pixel. */
    public static final int CHANNELS = 3;

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final float[] rgb;

    /**
     * Creates a patch.
     *
     * @param x frame x of the left column
     * @param y frame y of the top row
     * @param width width in pixels
     * @param height height in pixels
     * @param rgb {@code width * height * 3} linear values, row 0 first
     */
    public Patch(int x, int y, int width, int height, float[] rgb) {
        if (rgb.length != width * height * CHANNELS) {
            throw new IllegalArgumentException("patch samples do not match " + width + " x " + height);
        }
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.rgb = rgb;
    }

    /**
     * Frame x of the left column.
     *
     * @return x in pixels
     */
    public int x() {
        return this.x;
    }

    /**
     * Frame y of the top row.
     *
     * @return y in pixels
     */
    public int y() {
        return this.y;
    }

    /**
     * Width of the patch.
     *
     * @return the width in pixels
     */
    public int width() {
        return this.width;
    }

    /**
     * Height of the patch.
     *
     * @return the height in pixels
     */
    public int height() {
        return this.height;
    }

    /**
     * The linear samples, R G B per pixel, row 0 first.
     *
     * @return the shared array; do not modify
     */
    public float[] rgb() {
        return this.rgb;
    }
}
