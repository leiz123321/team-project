package view.stage;

/**
 * Small numeric helpers of the apparition shader: a table sine that is
 * accurate to a few parts in ten million (far below the 32-bit floats the
 * 3D runtime's shader computes with) and the GLSL functions the port uses.
 */
final class ApparitionMath {
    /** 2 pi. */
    static final double TAU = 2 * Math.PI;

    private static final int SINE_BITS = 13;
    private static final int SINE_SIZE = 1 << SINE_BITS;
    private static final int SINE_MASK = SINE_SIZE - 1;
    private static final double SINE_SCALE = SINE_SIZE / TAU;
    private static final float[] SINE = buildSine();
    private static final int EXPONENT_SHIFT = 52;
    private static final int EXPONENT_MASK = 0x7ff;
    private static final int EXPONENT_BIAS = 1023;
    private static final int LOG_BITS = 10;
    private static final int LOG_SIZE = 1 << LOG_BITS;
    private static final int LOG_MASK = LOG_SIZE - 1;
    private static final int FRACTION_BITS = 20;
    private static final int FRACTION_MASK = (1 << FRACTION_BITS) - 1;
    private static final double FRACTION_SCALE = 1.0 / (1 << FRACTION_BITS);
    private static final float[] LOG = buildLog();

    private ApparitionMath() {
    }

    private static float[] buildLog() {
        float[] table = new float[LOG_SIZE + 1];
        for (int i = 0; i <= LOG_SIZE; i++) {
            table[i] = (float) (Math.log(1 + i / (double) LOG_SIZE) / Math.log(2));
        }
        return table;
    }

    private static float[] buildSine() {
        float[] table = new float[SINE_SIZE + 1];
        for (int i = 0; i <= SINE_SIZE; i++) {
            table[i] = (float) Math.sin(i * TAU / SINE_SIZE);
        }
        return table;
    }

    /**
     * Sine by table and linear interpolation.
     *
     * @param angle the angle in radians, any size
     * @return its sine, within about 1e-7
     */
    static double sin(double angle) {
        double position = angle * SINE_SCALE;
        double whole = Math.floor(position);
        int index = ((int) (long) whole) & SINE_MASK;
        double fraction = position - whole;
        return SINE[index] + (SINE[index + 1] - SINE[index]) * fraction;
    }

    /**
     * Cosine by the sine table.
     *
     * @param angle the angle in radians
     * @return its cosine
     */
    static double cos(double angle) {
        return sin(angle + Math.PI / 2);
    }

    /**
     * GLSL {@code smoothstep}.
     *
     * @param low the lower edge
     * @param high the upper edge
     * @param x the value
     * @return 0 below the lower edge, 1 above the upper, a cubic in between
     */
    static double smoothstep(double low, double high, double x) {
        double t = (x - low) / (high - low);
        if (t <= 0) {
            return 0;
        }
        if (t >= 1) {
            return 1;
        }
        return t * t * (3 - 2 * t);
    }

    /**
     * Base-2 logarithm of a positive, normal number: the exponent of the
     * number plus the logarithm of its mantissa from a table, within about 1e-6.
     *
     * @param x a positive value
     * @return log2(x)
     */
    static double log2(double x) {
        long bits = Double.doubleToRawLongBits(x);
        int exponent = (int) ((bits >> EXPONENT_SHIFT) & EXPONENT_MASK) - EXPONENT_BIAS;
        // The top bits of the mantissa pick the table entry; the rest interpolate.
        int index = (int) (bits >> (EXPONENT_SHIFT - LOG_BITS)) & LOG_MASK;
        double fraction = ((bits >> (EXPONENT_SHIFT - LOG_BITS - FRACTION_BITS)) & FRACTION_MASK) * FRACTION_SCALE;
        return exponent + LOG[index] + (LOG[index + 1] - LOG[index]) * fraction;
    }

    /**
     * Fractional part, as GLSL {@code fract}.
     *
     * @param x the value
     * @return x - floor(x)
     */
    static double fract(double x) {
        return x - Math.floor(x);
    }
}
