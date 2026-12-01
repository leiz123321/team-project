package view.stage;

/**
 * The settings of the face filter that the pack documents under
 * {@code faces.filter}: the level-of-detail bias, and how the 2 x 2 samples
 * of a frame pixel are weighted at the outline of the card.
 *
 * <p>The corners of the 3D runtime's card are quadratic curves with the
 * corner as control point. A point at distances {@code a} and {@code b} from
 * the two nearest edges is on the printed face if both are positive and
 * either is at least the corner radius, or
 * {@code sqrt(a / r) + sqrt(b / r) >= 1}.
 *
 * <p>A pack whose layers were path traced names the pixel filter of its
 * renderer instead ({@code faces.filter.window}): the artwork is then
 * averaged over that window, as the renderer averaged the card itself.
 */
public final class FaceFilter {
    private static final String COVERAGE_MSAA = "msaa";
    private static final String COVERAGE_CENTRE = "centre";
    private static final String COVERAGE_NONE = "none";
    private static final double HALF = 0.5;
    private static final String WINDOW_KEY = "faces.filter.window";
    private static final String WINDOW_BLACKMAN_HARRIS = "blackman-harris";
    // The four terms of the Blackman-Harris window.
    private static final double[] BLACKMAN_HARRIS = {0.35875, -0.48829, 0.14128, -0.01168};

    private final double windowWidth;
    private final int windowTaps;
    private final double lodBias;
    private final String coverage;
    private final double[] positions;
    private final double cardWidth;
    private final double cardHeight;
    private final double cardRadius;

    /**
     * Reads the filter settings from the manifest.
     *
     * @param manifest the pack manifest
     */
    public FaceFilter(Manifest manifest) {
        this.lodBias = manifest.number("faces.filter.lodBias");
        this.coverage = manifest.text("faces.filter.coverage", COVERAGE_NONE);
        if (!COVERAGE_MSAA.equals(this.coverage) && !COVERAGE_CENTRE.equals(this.coverage)
                && !COVERAGE_NONE.equals(this.coverage)) {
            throw new IllegalStateException("unknown faces.filter.coverage: " + this.coverage);
        }
        this.positions = COVERAGE_MSAA.equals(this.coverage) ? manifest.numbers("faces.filter.msaa") : new double[0];
        this.cardWidth = manifest.number("card.width");
        this.cardHeight = manifest.number("card.height");
        this.cardRadius = manifest.number("card.radius");
        if (manifest.has(WINDOW_KEY)) {
            if (!WINDOW_BLACKMAN_HARRIS.equals(manifest.text(WINDOW_KEY))) {
                throw new IllegalStateException("unknown " + WINDOW_KEY + ": " + manifest.text(WINDOW_KEY));
            }
            this.windowWidth = manifest.number(WINDOW_KEY + ".width");
            this.windowTaps = manifest.integer(WINDOW_KEY + ".taps");
        }
        else {
            this.windowWidth = 0;
            this.windowTaps = 0;
        }
    }

    /**
     * Whether the artwork is averaged over the pixel filter of a path
     * tracer rather than sampled as the 3D runtime's graphics card does.
     *
     * @return true if the pack names a window
     */
    public boolean windowed() {
        return this.windowWidth > 0;
    }

    /**
     * The width of the window.
     *
     * @return the width in frame pixels, 0 if the pack names none
     */
    public double windowWidth() {
        return this.windowWidth;
    }

    /**
     * The number of samples taken across the window, each way.
     *
     * @return the number of taps
     */
    public int windowTaps() {
        return this.windowTaps;
    }

    /**
     * The weight of the window at a distance from the centre of the pixel,
     * along one axis; the weight of a point is the product of the two.
     *
     * @param offset the distance in frame pixels, within half the width
     * @return the weight
     */
    public double window(double offset) {
        double phase = 2 * Math.PI * (offset / this.windowWidth + HALF);
        double weight = 0;
        for (int term = 0; term < BLACKMAN_HARRIS.length; term++) {
            weight += BLACKMAN_HARRIS[term] * Math.cos(term * phase);
        }
        return weight;
    }

    /**
     * The level-of-detail bias added to the mip level.
     *
     * @return the bias
     */
    public double lodBias() {
        return this.lodBias;
    }

    /**
     * The weight of one of the 2 x 2 samples of a frame pixel: the share of
     * the multisample positions of its render pixel that lie on the printed
     * face.
     *
     * @param pixelToUv the map from frame pixels to texture uv
     * @param px frame x of the centre of the render pixel
     * @param py frame y of the centre of the render pixel
     * @param u texture u at that centre
     * @param v texture v at that centre
     * @param scratch two values of working space
     * @return the weight, 0..1
     */
    public double coverage(Homography pixelToUv, double px, double py, double u, double v, double[] scratch) {
        if (COVERAGE_NONE.equals(this.coverage)) {
            return 1;
        }
        if (COVERAGE_CENTRE.equals(this.coverage)) {
            return onFace(u, v) ? 1 : 0;
        }
        double weight = 0;
        double share = 2.0 / this.positions.length;
        for (int m = 0; m < this.positions.length; m += 2) {
            // Positions are in render pixels, which are half frame pixels.
            pixelToUv.map(px + HALF * this.positions[m], py + HALF * this.positions[m + 1], scratch);
            if (onFace(scratch[0], scratch[1])) {
                weight += share;
            }
        }
        return weight;
    }

    /**
     * Whether a texture coordinate lies on the printed face of the card.
     *
     * @param u texture u
     * @param v texture v
     * @return true inside the rounded outline
     */
    public boolean onFace(double u, double v) {
        double a = this.cardWidth / 2 - Math.abs(u - HALF) * this.cardWidth;
        double b = this.cardHeight / 2 - Math.abs(v - HALF) * this.cardHeight;
        if (a < 0 || b < 0) {
            return false;
        }
        return a >= this.cardRadius || b >= this.cardRadius
                || Math.sqrt(a / this.cardRadius) + Math.sqrt(b / this.cardRadius) >= 1;
    }
}
