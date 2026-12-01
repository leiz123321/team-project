package view.stage;

/**
 * The display transform of the pack, every constant read from the manifest:
 * scene-linear light goes through ACES filmic tone mapping at the manifest's
 * exposure and the sRGB output curve, then the grade of the 3D runtime's
 * finish pass (vignette, slight desaturation, toe and highlight tints, fade),
 * and finally animated film grain.
 *
 * <p>{@link #reference} is the documented formula in double precision.
 * {@link #convert} is the same arithmetic in single precision with a table
 * for the output curve; it is what the renderer runs per pixel.
 */
public final class DisplayTransform {
    /** Scale of the cached display values: they are stored in 8-bit steps. */
    public static final float STEPS = 255f;

    private static final int CHANNELS = 3;
    private static final int MATRIX_VALUES = 9;
    private static final int OETF_INTERVALS = 4096;
    private static final double HALF = 0.5;
    private static final int HASH_MULTIPLIER_1 = 0x7feb352d;
    private static final int HASH_MULTIPLIER_2 = 0x846ca68b;
    private static final int HASH_FRAME_STRIDE = 0x9e3779b1;
    private static final int HASH_SHIFT_HIGH = 16;
    private static final int HASH_SHIFT_MID = 15;
    private static final int HALF_WORD_MASK = 0xffff;
    private static final float HALF_WORD_SCALE = 1f / 65536f;

    private final int width;
    private final int height;
    private final double exposureScale;
    private final double[] input;
    private final double[] output;
    private final double[] numerator;
    private final double[] denominator;
    private final double oetfExponent;
    private final double oetfScale;
    private final double oetfOffset;
    private final double oetfSlope;
    private final double oetfThreshold;
    private final double vignetteAmount;
    private final double vignetteInner;
    private final double vignetteOuter;
    private final double[] vignetteAspect;
    private final double[] luma;
    private final double saturation;
    private final double[] toeTint;
    private final double[] toeRange;
    private final double[] highTint;
    private final double[] highRange;
    private final double fade;
    private final double grainAmount;
    private final double grainHighlightScale;
    private final double[] grainRange;
    private final double grainFps;
    private final int grainFrames;

    private final float[] oetfTable = new float[OETF_INTERVALS + 2];
    private final float[] vignette;

    /**
     * Reads the transform from the manifest.
     *
     * @param manifest the pack manifest
     */
    public DisplayTransform(Manifest manifest) {
        this.width = manifest.integer("frame.width");
        this.height = manifest.integer("frame.height");
        this.exposureScale = manifest.number("display.exposure") / manifest.number("display.aces.exposureDivisor");
        this.input = manifest.numbers("display.aces.input", MATRIX_VALUES);
        this.output = manifest.numbers("display.aces.output", MATRIX_VALUES);
        this.numerator = manifest.numbers("display.aces.fit.numerator", CHANNELS);
        this.denominator = manifest.numbers("display.aces.fit.denominator", CHANNELS);
        this.oetfExponent = manifest.number("display.oetf.exponent");
        this.oetfScale = manifest.number("display.oetf.scale");
        this.oetfOffset = manifest.number("display.oetf.offset");
        this.oetfSlope = manifest.number("display.oetf.linearSlope");
        this.oetfThreshold = manifest.number("display.oetf.threshold");
        this.vignetteAmount = manifest.number("display.vignette.amount");
        this.vignetteInner = manifest.number("display.vignette.inner");
        this.vignetteOuter = manifest.number("display.vignette.outer");
        this.vignetteAspect = manifest.numbers("display.vignette.aspect", 2);
        this.luma = manifest.numbers("display.luma", CHANNELS);
        this.saturation = manifest.number("display.saturation");
        this.toeTint = manifest.numbers("display.toe.tint", CHANNELS);
        this.toeRange = manifest.numbers("display.toe.range", 2);
        this.highTint = manifest.numbers("display.highlight.tint", CHANNELS);
        this.highRange = manifest.numbers("display.highlight.range", 2);
        this.fade = manifest.number("display.fade");
        this.grainAmount = manifest.number("display.grain.amount");
        this.grainHighlightScale = manifest.number("display.grain.highlightScale");
        this.grainRange = manifest.numbers("display.grain.range", 2);
        this.grainFps = manifest.number("display.grain.fps");
        this.grainFrames = manifest.integer("display.grain.frames");

        for (int i = 0; i < this.oetfTable.length; i++) {
            this.oetfTable[i] = (float) oetf(Math.min(1.0, i / (double) OETF_INTERVALS));
        }
        this.vignette = new float[this.width * this.height];
        for (int j = 0; j < this.height; j++) {
            for (int i = 0; i < this.width; i++) {
                this.vignette[j * this.width + i] = (float) vignetteAt(i, j);
            }
        }
    }

    // -- The documented formula, in double precision -------------------------

    /**
     * Tone mapping (step 1 of the manifest): three.js ACES filmic.
     *
     * @param rgb scene-linear colour in, tone-mapped linear colour out (clamped to 0..1)
     */
    public void toneMap(double[] rgb) {
        double r = Math.max(0, rgb[0]) * this.exposureScale;
        double g = Math.max(0, rgb[1]) * this.exposureScale;
        double b = Math.max(0, rgb[2]) * this.exposureScale;
        double x = fit(this.input[0] * r + this.input[1] * g + this.input[2] * b);
        double y = fit(this.input[3] * r + this.input[4] * g + this.input[5] * b);
        double z = fit(this.input[6] * r + this.input[7] * g + this.input[8] * b);
        rgb[0] = ColorMath.clamp01(this.output[0] * x + this.output[1] * y + this.output[2] * z);
        rgb[1] = ColorMath.clamp01(this.output[3] * x + this.output[4] * y + this.output[5] * z);
        rgb[2] = ColorMath.clamp01(this.output[6] * x + this.output[7] * y + this.output[8] * z);
    }

    /**
     * The output transfer function (step 2), exactly as three.js writes it.
     *
     * @param linear a tone-mapped linear value, 0..1
     * @return the display value
     */
    public double oetf(double linear) {
        if (linear <= this.oetfThreshold) {
            return linear * this.oetfSlope;
        }
        return this.oetfScale * Math.pow(linear, this.oetfExponent) - this.oetfOffset;
    }

    /**
     * The vignette factor (step 3) at a pixel.
     *
     * @param i pixel column
     * @param j pixel row
     * @return the factor the display colour is multiplied by
     */
    public double vignetteAt(int i, int j) {
        double qx = ((i + HALF) / this.width - HALF) * this.vignetteAspect[0];
        double qy = ((j + HALF) / this.height - HALF) * this.vignetteAspect[1];
        double distance = Math.sqrt(qx * qx + qy * qy);
        return 1 - this.vignetteAmount * ColorMath.smoothstep(this.vignetteInner, this.vignetteOuter, distance);
    }

    /**
     * The whole transform without grain (steps 1 to 7) for one pixel.
     *
     * @param rgb scene-linear colour in, display colour out (not yet clamped or rounded)
     * @param i pixel column
     * @param j pixel row
     * @return the luma the grain is weighted by (step 4's luma)
     */
    public double reference(double[] rgb, int i, int j) {
        toneMap(rgb);
        double v = vignetteAt(i, j);
        double r = oetf(rgb[0]) * v;
        double g = oetf(rgb[1]) * v;
        double b = oetf(rgb[2]) * v;
        double l = this.luma[0] * r + this.luma[1] * g + this.luma[2] * b;
        double toe = 1 - ColorMath.smoothstep(this.toeRange[0], this.toeRange[1], l);
        double high = ColorMath.smoothstep(this.highRange[0], this.highRange[1], l);
        rgb[0] = (l + (r - l) * this.saturation + this.toeTint[0] * toe + this.highTint[0] * high) * this.fade;
        rgb[1] = (l + (g - l) * this.saturation + this.toeTint[1] * toe + this.highTint[1] * high) * this.fade;
        rgb[2] = (l + (b - l) * this.saturation + this.toeTint[2] * toe + this.highTint[2] * high) * this.fade;
        return l;
    }

    /**
     * How strongly the grain shows at a luma (step 8).
     *
     * @param l the luma of step 4
     * @return the grain amplitude in display units
     */
    public double grainGain(double l) {
        double highlight = ColorMath.smoothstep(this.grainRange[0], this.grainRange[1], l);
        return this.grainAmount * ColorMath.mix(1, this.grainHighlightScale, highlight);
    }

    /**
     * The grain frame counter at a stage time: the grain pattern changes at
     * the manifest's rate and repeats after {@code display.grain.frames}.
     *
     * @param time the stage clock in seconds
     * @return the frame number
     */
    public int grainFrame(double time) {
        long frame = Math.round(time * this.grainFps);
        return (int) Math.floorMod(frame, (long) this.grainFrames);
    }

    /**
     * The film grain sample of a pixel in a frame: triangular noise in -1..1
     * with zero mean, independent from pixel to pixel and frame to frame.
     * The manifest allows any noise with the distribution and rate of the
     * runtime's; this one is an integer hash, cheap enough for every pixel
     * of every frame.
     *
     * @param pixel the pixel index, {@code row * width + column}
     * @param frame the grain frame counter
     * @return the noise value
     */
    public static float grainNoise(int pixel, int frame) {
        int h = pixel + frame * HASH_FRAME_STRIDE;
        h ^= h >>> HASH_SHIFT_HIGH;
        h *= HASH_MULTIPLIER_1;
        h ^= h >>> HASH_SHIFT_MID;
        h *= HASH_MULTIPLIER_2;
        h ^= h >>> HASH_SHIFT_HIGH;
        int first = h & HALF_WORD_MASK;
        int second = h >>> HASH_SHIFT_HIGH;
        return (first + second) * HALF_WORD_SCALE - 1f;
    }

    // -- The same arithmetic for the renderer --------------------------------

    /**
     * Converts a run of pixels of one row from scene-linear light to cached
     * display values.
     *
     * @param linear linear colours, three values per pixel
     * @param offset index in {@code linear} of the first value of the first pixel
     * @param pixel frame index of the first pixel, {@code row * width + column}
     * @param count number of pixels
     * @param display receives the display colour in 8-bit steps (not rounded) at {@code 3 * pixel}
     * @param gain receives the grain amplitude in 8-bit steps at {@code pixel}
     */
    public void convert(float[] linear, int offset, int pixel, int count, float[] display, float[] gain) {
        // Constants are copied to locals: the arrays written below could alias any float array field.
        final float scale = (float) this.exposureScale;
        final float i0 = (float) this.input[0];
        final float i1 = (float) this.input[1];
        final float i2 = (float) this.input[2];
        final float i3 = (float) this.input[3];
        final float i4 = (float) this.input[4];
        final float i5 = (float) this.input[5];
        final float i6 = (float) this.input[6];
        final float i7 = (float) this.input[7];
        final float i8 = (float) this.input[8];
        final float o0 = (float) this.output[0];
        final float o1 = (float) this.output[1];
        final float o2 = (float) this.output[2];
        final float o3 = (float) this.output[3];
        final float o4 = (float) this.output[4];
        final float o5 = (float) this.output[5];
        final float o6 = (float) this.output[6];
        final float o7 = (float) this.output[7];
        final float o8 = (float) this.output[8];
        final float n0 = (float) this.numerator[0];
        final float n1 = (float) this.numerator[1];
        final float n2 = (float) this.numerator[2];
        final float d0 = (float) this.denominator[0];
        final float d1 = (float) this.denominator[1];
        final float d2 = (float) this.denominator[2];
        final float lumaR = (float) this.luma[0];
        final float lumaG = (float) this.luma[1];
        final float lumaB = (float) this.luma[2];
        final float sat = (float) this.saturation;
        final float toeLow = (float) this.toeRange[0];
        final float toeSpan = 1f / (float) (this.toeRange[1] - this.toeRange[0]);
        final float highLow = (float) this.highRange[0];
        final float highSpan = 1f / (float) (this.highRange[1] - this.highRange[0]);
        final float grainLow = (float) this.grainRange[0];
        final float grainSpan = 1f / (float) (this.grainRange[1] - this.grainRange[0]);
        final float toeR = (float) this.toeTint[0];
        final float toeG = (float) this.toeTint[1];
        final float toeB = (float) this.toeTint[2];
        final float highR = (float) this.highTint[0];
        final float highG = (float) this.highTint[1];
        final float highB = (float) this.highTint[2];
        final float fadeSteps = (float) this.fade * STEPS;
        final float grainSteps = (float) this.grainAmount * STEPS;
        final float grainFall = (float) this.grainHighlightScale - 1f;
        final float[] table = this.oetfTable;
        final float[] vignetteMap = this.vignette;

        int source = offset;
        int target = pixel * CHANNELS;
        for (int p = pixel; p < pixel + count; p++, source += CHANNELS, target += CHANNELS) {
            float r = Math.max(0f, linear[source]) * scale;
            float g = Math.max(0f, linear[source + 1]) * scale;
            float b = Math.max(0f, linear[source + 2]) * scale;
            // ACES: input matrix, the rational fit per channel, output matrix.
            float x = i0 * r + i1 * g + i2 * b;
            float y = i3 * r + i4 * g + i5 * b;
            float z = i6 * r + i7 * g + i8 * b;
            x = (x * (n0 * x + n1) + n2) / (x * (d0 * x + d1) + d2);
            y = (y * (n0 * y + n1) + n2) / (y * (d0 * y + d1) + d2);
            z = (z * (n0 * z + n1) + n2) / (z * (d0 * z + d1) + d2);
            float tr = o0 * x + o1 * y + o2 * z;
            float tg = o3 * x + o4 * y + o5 * z;
            float tb = o6 * x + o7 * y + o8 * z;
            // Output curve through the table, then the vignette.
            float v = vignetteMap[p];
            tr = (tr < 0f ? 0f : Math.min(tr, 1f)) * OETF_INTERVALS;
            tg = (tg < 0f ? 0f : Math.min(tg, 1f)) * OETF_INTERVALS;
            tb = (tb < 0f ? 0f : Math.min(tb, 1f)) * OETF_INTERVALS;
            int ir = (int) tr;
            int ig = (int) tg;
            int ib = (int) tb;
            float dr = (table[ir] + (table[ir + 1] - table[ir]) * (tr - ir)) * v;
            float dg = (table[ig] + (table[ig + 1] - table[ig]) * (tg - ig)) * v;
            float db = (table[ib] + (table[ib + 1] - table[ib]) * (tb - ib)) * v;
            // Grade: desaturate toward the luma, tint the toe and the highlights.
            float l = lumaR * dr + lumaG * dg + lumaB * db;
            float toe = (l - toeLow) * toeSpan;
            toe = toe < 0f ? 0f : Math.min(toe, 1f);
            toe = 1f - toe * toe * (3f - 2f * toe);
            float high = (l - highLow) * highSpan;
            high = high < 0f ? 0f : Math.min(high, 1f);
            high = high * high * (3f - 2f * high);
            display[target] = (l + (dr - l) * sat + toeR * toe + highR * high) * fadeSteps;
            display[target + 1] = (l + (dg - l) * sat + toeG * toe + highG * high) * fadeSteps;
            display[target + 2] = (l + (db - l) * sat + toeB * toe + highB * high) * fadeSteps;
            // Grain shows less in the highlights.
            float bright = (l - grainLow) * grainSpan;
            bright = bright < 0f ? 0f : Math.min(bright, 1f);
            bright = bright * bright * (3f - 2f * bright);
            gain[p] = grainSteps * (1f + grainFall * bright);
        }
    }

    private double fit(double v) {
        return (v * (this.numerator[0] * v + this.numerator[1]) + this.numerator[2])
                / (v * (this.denominator[0] * v + this.denominator[1]) + this.denominator[2]);
    }
}
