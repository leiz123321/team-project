package view.stage;

/**
 * What the drawing of moving things shares: how many samples of the exposure
 * a motion needs, the per-thread row in which the samples of an object are
 * accumulated into one premultiplied layer, and the laying of that layer
 * over the room.
 *
 * <p>An object in motion is sampled at several moments of the shutter
 * interval that ends at the frame time. The samples, and with a weight the
 * settled sprite the motion starts from or ends in, are added up row by row;
 * each finished row is laid over the room once. Mixing layers and then
 * compositing once is a true cross-fade: nothing behind shows through in
 * the middle of it.
 */
final class MotionBlur {
    /** Exposure time of a frame: half the frame interval at 30 frames per second. */
    static final double SHUTTER_SECONDS = 1.0 / 60;
    /** Largest number of samples of the exposure taken for one object. */
    static final int MAX_SAMPLES = 32;
    /** Rows of an object that one band of the thread pool draws. */
    static final int BAND_ROWS = 8;
    /** Values per pixel of an accumulated layer: premultiplied R, G, B and alpha. */
    static final int RGBA = 4;
    /** Half a pixel: the centre of a pixel lies this far from its corner. */
    static final float HALF = 0.5f;

    /** A sample is taken for about every this many pixels the object travels during the exposure. */
    private static final double PIXELS_PER_SAMPLE = 3.0;
    /** Largest number of places at which the artwork of one sample is looked up along its way. */
    private static final int MAX_TAPS = 4;
    /** Largest number of lookups of the artwork that all samples of one object take together at a pixel. */
    private static final int MAX_LOOKUPS = 32;
    private static final double STILL_PIXELS = 0.05;
    private static final int ROOM = 3;
    private static final int DITHER_X = 0x9e3779b1;
    private static final int DITHER_Y = 0x85ebca77;
    private static final int DITHER_SAMPLE = 0x27d4eb2f;
    private static final int DITHER_MIX = 0x2c1b3c6d;
    private static final int DITHER_SHIFT = 15;
    private static final int DITHER_DROP = 8;
    private static final float DITHER_SCALE = 1f / (1 << 24);

    private final int width;
    private final float[] linear;
    private final float[] unit;
    private final ThreadLocal<float[]> rows;
    private final ThreadLocal<float[]> colours = ThreadLocal.withInitial(() -> new float[RGBA]);
    private float[] room;

    MotionBlur(StagePack pack) {
        this.width = pack.width();
        this.linear = pack.linear8();
        this.unit = ColorMath.unitTable8();
        int rowValues = RGBA * this.width;
        this.rows = ThreadLocal.withInitial(() -> new float[rowValues]);
    }

    /**
     * Sets the room the layers of this frame are laid over.
     *
     * @param roomBuffer the linear room buffer, three values per pixel; null when the frame is done
     */
    void setRoom(float[] roomBuffer) {
        this.room = roomBuffer;
    }

    /**
     * The calling thread's row for accumulating a layer.
     *
     * @return four values per pixel of a frame row; its content is whatever was left in it
     */
    float[] row() {
        return this.rows.get();
    }

    /**
     * The calling thread's scratch colour.
     *
     * @return four values
     */
    float[] colour() {
        return this.colours.get();
    }

    /**
     * The number of bands of {@link #BAND_ROWS} rows that cover a range of rows.
     *
     * @param top the first row
     * @param bottom the row after the last
     * @return the number of bands
     */
    static int bands(int top, int bottom) {
        return (bottom - top + BAND_ROWS - 1) / BAND_ROWS;
    }

    /**
     * The fraction of a motion's duration that has passed at a time.
     *
     * @param time the stage time
     * @param start the stage time the motion started at
     * @param duration how long it lasts, in seconds
     * @return the progress, clamped to 0..1
     */
    static double progress(double time, double start, double duration) {
        return duration <= 0 ? 1 : ColorMath.clamp01((time - start) / duration);
    }

    /**
     * How many samples of the exposure an object needs.
     *
     * @param pixels how far the object travels on screen during the exposure
     * @return one for an object at rest, otherwise two to {@link #MAX_SAMPLES}
     */
    static int sampleCount(double pixels) {
        if (pixels < STILL_PIXELS) {
            return 1;
        }
        return Math.max(2, Math.min(MAX_SAMPLES, (int) Math.ceil(pixels / PIXELS_PER_SAMPLE)));
    }

    /**
     * How many times the artwork of one sample is looked up along the way
     * the object travels during the sample's slice of the exposure: often
     * enough for the lookups to lie about a pixel apart, so that the artwork
     * smears instead of breaking up into grain. The outline of an object
     * does not need this; it is softened analytically. An object that flies
     * so fast that it takes many samples gets fewer lookups per sample: the
     * work per pixel stays bounded, and a long streak hides its grain.
     *
     * @param pixels how far the object travels on screen during the slice
     * @param samples the number of samples of the exposure the object takes
     * @return one for an object that barely moves, otherwise up to {@link #MAX_TAPS}
     */
    static int tapCount(double pixels, int samples) {
        int allowed = Math.min(MAX_TAPS, MAX_LOOKUPS / Math.max(1, samples));
        return Math.max(1, Math.min(allowed, (int) Math.ceil(pixels)));
    }

    /**
     * The moment of one lookup within a sample's slice of the exposure: the
     * lookups divide the slice evenly, and the pixel's own dither shifts
     * each within its share.
     *
     * @param tap the number of the lookup, 0 to {@code taps - 1}
     * @param taps the number of lookups of the sample
     * @param dither the pixel's dither for the sample, -0.5 inclusive to 0.5 exclusive
     * @return the moment, -0.5 for the start of the slice to 0.5 for its end
     */
    static double tapMoment(int tap, int taps, float dither) {
        return (tap + HALF + dither) / taps - HALF;
    }

    /**
     * A fixed pseudo-random value per pixel and sample. A pixel that looks at
     * its own moment within a sample's slice of the exposure turns the steps
     * between samples into fine grain.
     *
     * @param x pixel column
     * @param y pixel row
     * @param sample the sample number
     * @return a value from -0.5 inclusive to 0.5 exclusive
     */
    static float dither(int x, int y, int sample) {
        int h = x * DITHER_X + y * DITHER_Y + sample * DITHER_SAMPLE;
        h ^= h >>> DITHER_SHIFT;
        h *= DITHER_MIX;
        h ^= h >>> DITHER_SHIFT;
        return (h >>> DITHER_DROP) * DITHER_SCALE - HALF;
    }

    /** Lays an accumulated premultiplied layer over one row of the room. */
    void composite(float[] acc, int y, int x0, int x1) {
        float[] roomBuffer = this.room;
        int d = ROOM * (y * this.width + x0);
        int s = 0;
        for (int x = x0; x < x1; x++, d += ROOM, s += RGBA) {
            float alpha = acc[s + 3];
            if (alpha <= 0f && acc[s] <= 0f && acc[s + 1] <= 0f && acc[s + 2] <= 0f) {
                continue;
            }
            float rest = 1f - Math.min(1f, alpha);
            roomBuffer[d] = acc[s] + roomBuffer[d] * rest;
            roomBuffer[d + 1] = acc[s + 1] + roomBuffer[d + 1] * rest;
            roomBuffer[d + 2] = acc[s + 2] + roomBuffer[d + 2] * rest;
        }
    }

    /** Adds a settled sprite, weighted, to one row of an accumulated layer. */
    void addSprite(float[] acc, Sprite sprite, float weight, int y, int x0, int x1) {
        if (sprite == null || weight <= 0f || y < sprite.y() || y >= sprite.y() + sprite.height()) {
            return;
        }
        int left = Math.max(x0, sprite.x());
        int right = Math.min(x1, sprite.x() + sprite.width());
        byte[] samples = sprite.samples();
        int s = Sprite.CHANNELS * ((y - sprite.y()) * sprite.width() + left - sprite.x());
        int a = RGBA * (left - x0);
        for (int x = left; x < right; x++, s += Sprite.CHANNELS, a += RGBA) {
            acc[a] += weight * this.linear[samples[s] & ColorMath.MAX_8];
            acc[a + 1] += weight * this.linear[samples[s + 1] & ColorMath.MAX_8];
            acc[a + 2] += weight * this.linear[samples[s + 2] & ColorMath.MAX_8];
            acc[a + 3] += weight * this.unit[samples[s + 3] & ColorMath.MAX_8];
        }
    }

    /** Adds a relit card, weighted, to one row of an accumulated layer. */
    void addCard(float[] acc, LitCard lit, float weight, int y, int x0, int x1) {
        if (lit == null || weight <= 0f || y < lit.y() || y >= lit.y() + lit.height()) {
            return;
        }
        int left = Math.max(x0, lit.x());
        int right = Math.min(x1, lit.x() + lit.width());
        float[] rgb = lit.rgb();
        float[] alpha = lit.alpha();
        int p = (y - lit.y()) * lit.width() + left - lit.x();
        int a = RGBA * (left - x0);
        for (int x = left; x < right; x++, p++, a += RGBA) {
            acc[a] += weight * rgb[ROOM * p];
            acc[a + 1] += weight * rgb[ROOM * p + 1];
            acc[a + 2] += weight * rgb[ROOM * p + 2];
            acc[a + 3] += weight * alpha[p];
        }
    }

    /** Adds light without alpha, weighted, to one row of an accumulated layer. */
    void addLight(float[] acc, Object light, float weight, int y, int x0, int x1) {
        if (light instanceof LightLayer) {
            LightLayer layer = (LightLayer) light;
            if (y < layer.y() || y >= layer.y() + layer.height()) {
                return;
            }
            int left = Math.max(x0, layer.x());
            int right = Math.min(x1, layer.x() + layer.width());
            byte[] samples = layer.samples();
            int s = LightLayer.CHANNELS * ((y - layer.y()) * layer.width() + left - layer.x());
            int a = RGBA * (left - x0);
            for (int x = left; x < right; x++, s += LightLayer.CHANNELS, a += RGBA) {
                acc[a] += weight * this.linear[samples[s] & ColorMath.MAX_8];
                acc[a + 1] += weight * this.linear[samples[s + 1] & ColorMath.MAX_8];
                acc[a + 2] += weight * this.linear[samples[s + 2] & ColorMath.MAX_8];
            }
        }
        else {
            Patch patch = (Patch) light;
            if (y < patch.y() || y >= patch.y() + patch.height()) {
                return;
            }
            int left = Math.max(x0, patch.x());
            int right = Math.min(x1, patch.x() + patch.width());
            float[] rgb = patch.rgb();
            int s = Patch.CHANNELS * ((y - patch.y()) * patch.width() + left - patch.x());
            int a = RGBA * (left - x0);
            for (int x = left; x < right; x++, s += Patch.CHANNELS, a += RGBA) {
                acc[a] += weight * rgb[s];
                acc[a + 1] += weight * rgb[s + 1];
                acc[a + 2] += weight * rgb[s + 2];
            }
        }
    }
}
