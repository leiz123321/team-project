package view.stage;

/**
 * Scalar colour and interpolation helpers shared by the stage: the sRGB
 * transfer curve of IEC 61966-2-1, the decoding tables of the asset pack,
 * and the GLSL-style {@code smoothstep}.
 */
public final class ColorMath {
    /** Number of values an 8-bit sample can take. */
    public static final int LEVELS_8 = 256;
    /** Largest 8-bit sample. */
    public static final int MAX_8 = 255;
    /** Number of values a 16-bit sample can take. */
    public static final int LEVELS_16 = 65536;
    /** Largest 16-bit sample. */
    public static final int MAX_16 = 65535;

    private static final double SRGB_DECODE_THRESHOLD = 0.04045;
    private static final double SRGB_ENCODE_THRESHOLD = 0.0031308;
    private static final double SRGB_LINEAR_SLOPE = 12.92;
    private static final double SRGB_OFFSET = 0.055;
    private static final double SRGB_SCALE = 1.055;
    private static final double SRGB_GAMMA = 2.4;

    /** Alpha of an 8-bit sample as a fraction. */
    private static final float[] UNIT_8 = buildUnit8();
    /** One minus the alpha of an 8-bit sample: how much of the destination survives. */
    private static final float[] KEEP_8 = buildKeep8();
    /** Surface albedo of an 8-bit sRGB sample (no exposure factor). */
    private static final float[] ALBEDO_8 = buildAlbedo8();

    private ColorMath() {
    }

    /**
     * Decodes an sRGB-encoded value to linear light.
     *
     * @param encoded the encoded value, 0..1
     * @return the linear value
     */
    public static double srgbDecode(double encoded) {
        if (encoded <= SRGB_DECODE_THRESHOLD) {
            return encoded / SRGB_LINEAR_SLOPE;
        }
        return Math.pow((encoded + SRGB_OFFSET) / SRGB_SCALE, SRGB_GAMMA);
    }

    /**
     * Encodes linear light with the sRGB transfer curve.
     *
     * @param linear the linear value, 0..1
     * @return the encoded value
     */
    public static double srgbEncode(double linear) {
        if (linear <= SRGB_ENCODE_THRESHOLD) {
            return SRGB_LINEAR_SLOPE * linear;
        }
        return SRGB_SCALE * Math.pow(linear, 1 / SRGB_GAMMA) - SRGB_OFFSET;
    }

    /**
     * GLSL {@code smoothstep}: 0 below {@code low}, 1 above {@code high}, a
     * cubic in between.
     *
     * @param low the lower edge
     * @param high the upper edge
     * @param x the value
     * @return the smooth step, 0..1
     */
    public static double smoothstep(double low, double high, double x) {
        double t = clamp01((x - low) / (high - low));
        return t * t * (3 - 2 * t);
    }

    /**
     * The cubic of {@link #smoothstep} for a value that is already a fraction.
     *
     * @param t the fraction; it is clamped to 0..1
     * @return the smooth fraction
     */
    public static double smooth(double t) {
        double c = clamp01(t);
        return c * c * (3 - 2 * c);
    }

    /**
     * Clamps a value to 0..1.
     *
     * @param x the value
     * @return the clamped value
     */
    public static double clamp01(double x) {
        return x < 0 ? 0 : Math.min(x, 1);
    }

    /**
     * Linear interpolation.
     *
     * @param a the value at 0
     * @param b the value at 1
     * @param t the fraction
     * @return the interpolated value
     */
    public static double mix(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /**
     * Builds the table that decodes 8-bit layer samples to scene-linear light.
     *
     * @param exposure the exposure the pack was encoded with
     * @return 256 linear values
     */
    public static float[] linearTable8(double exposure) {
        float[] table = new float[LEVELS_8];
        for (int i = 0; i < LEVELS_8; i++) {
            table[i] = (float) (srgbDecode(i / (double) MAX_8) / exposure);
        }
        return table;
    }

    /**
     * Builds the table that decodes 16-bit layer samples to scene-linear light.
     *
     * @param exposure the exposure the pack was encoded with
     * @return 65536 linear values
     */
    public static float[] linearTable16(double exposure) {
        float[] table = new float[LEVELS_16];
        for (int i = 0; i < LEVELS_16; i++) {
            table[i] = (float) (srgbDecode(i / (double) MAX_16) / exposure);
        }
        return table;
    }

    /**
     * The table that turns an 8-bit alpha into a fraction.
     *
     * @return 256 values, {@code i / 255}; shared, do not modify
     */
    public static float[] unitTable8() {
        return UNIT_8;
    }

    /**
     * The table that turns an 8-bit alpha into what remains of the destination.
     *
     * @return 256 values, {@code 1 - i / 255}; shared, do not modify
     */
    public static float[] keepTable8() {
        return KEEP_8;
    }

    /**
     * The table that decodes 8-bit sRGB artwork to surface albedo.
     *
     * @return 256 linear values without exposure factor; shared, do not modify
     */
    public static float[] albedoTable8() {
        return ALBEDO_8;
    }

    private static float[] buildUnit8() {
        float[] table = new float[LEVELS_8];
        for (int i = 0; i < LEVELS_8; i++) {
            table[i] = i / (float) MAX_8;
        }
        return table;
    }

    private static float[] buildKeep8() {
        float[] table = new float[LEVELS_8];
        for (int i = 0; i < LEVELS_8; i++) {
            table[i] = 1f - i / (float) MAX_8;
        }
        return table;
    }

    private static float[] buildAlbedo8() {
        float[] table = new float[LEVELS_8];
        for (int i = 0; i < LEVELS_8; i++) {
            table[i] = (float) srgbDecode(i / (double) MAX_8);
        }
        return table;
    }
}
