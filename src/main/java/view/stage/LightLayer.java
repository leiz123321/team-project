package view.stage;

/**
 * A pre-rendered layer of light without alpha, cropped to its bounding box:
 * 8-bit RGB samples as stored in the pack. It is added to the frame, scaled
 * by the strength of the lamp that throws it.
 */
public final class LightLayer {
    /** Samples per pixel. */
    public static final int CHANNELS = 3;

    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final byte[] samples;

    /**
     * Creates a light layer.
     *
     * @param x frame x of the left column
     * @param y frame y of the top row
     * @param width width in pixels
     * @param height height in pixels
     * @param samples {@code width * height * 3} raw samples, row 0 first, R G B
     */
    public LightLayer(int x, int y, int width, int height, byte[] samples) {
        if (samples.length != width * height * CHANNELS) {
            throw new IllegalArgumentException("light samples do not match " + width + " x " + height);
        }
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.samples = samples;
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
     * Width of the layer.
     *
     * @return the width in pixels
     */
    public int width() {
        return this.width;
    }

    /**
     * Height of the layer.
     *
     * @return the height in pixels
     */
    public int height() {
        return this.height;
    }

    /**
     * The raw samples, R G B per pixel, row 0 first.
     *
     * @return the shared array; do not modify
     */
    public byte[] samples() {
        return this.samples;
    }
}
