package view.stage;

import java.util.Arrays;

/**
 * Draws the body of an apparition into the light layer, a band of rows at a
 * time: for every frame pixel of the band, the render pixels of the 3D
 * runtime that it is the mean of.
 *
 * <p>The runtime draws at twice the frame size, so a frame pixel is four
 * render pixels, each shaded once in its middle; and it draws with 4x
 * multisampling, so where the outline of the solid body crosses a render
 * pixel, each of the surfaces in it counts with the share of the four
 * multisample positions that it covers, shaded once, in the middle of the
 * render pixel, on the plane of its triangle. Accordingly a frame pixel is
 * drawn in one of three ways:
 * <ul>
 * <li>where nothing but the wide, smooth aura of the figure can show, from
 *     one sample in its middle;</li>
 * <li>where the outline of the solid body passes through it (the surfaces
 *     its four render pixels meet do not lie on one another's planes, or a
 *     surface is seen nearly edge-on), from the sixteen multisample
 *     positions, as the runtime does;</li>
 * <li>everywhere else from its four render pixels.</li>
 * </ul>
 *
 * <p>That is full sampling. At reduced sampling a frame pixel away from the
 * outline is drawn from the two render pixels on one of its diagonals, and
 * one on the outline from its four render pixels without multisampling. At
 * the lowest sampling one ray is cast through the middle of every frame
 * pixel; where what it meets continues what the rays of the four pixels
 * around it meet, the pixel is shaded once, there, over a footprint between
 * that of a render pixel and its own; where it does not, the outline
 * passes, and the pixel is drawn as at reduced sampling.
 *
 * <p>One instance serves one thread.
 */
final class ApparitionBody {
    /** Samples per frame pixel: the runtime's 2 x 2 render pixels. */
    static final int SAMPLES = 4;

    private static final int LIGHT = ApparitionFrame.LIGHT_CHANNELS;
    private static final int FRAGMENTS = ApparitionTracer.MAX_FRAGMENTS;
    private static final double HALF = 0.5;
    private static final double QUARTER = 0.25;
    /** Offsets of the centres of the four render pixels of a frame pixel. */
    private static final double[] SAMPLE_X = {QUARTER, 1 - QUARTER, QUARTER, 1 - QUARTER};
    private static final double[] SAMPLE_Y = {QUARTER, QUARTER, 1 - QUARTER, 1 - QUARTER};
    /** The pairs of render pixels of a frame pixel that lie side by side or one above the other. */
    private static final int[] NEIGHBOURS = {0, 1, 2, 3, 0, 2, 1, 3};
    /** A footprint taken from the fragments is trusted while it stays within this factor of that of the plane. */
    private static final double FOOTPRINT_TRUST = 4;
    /** The body can hang this far below and above where its ray meets the plane, in image heights. */
    private static final double OVERHANG_BELOW = 0.06;
    private static final double OVERHANG_ABOVE = 0.04;
    /**
     * The outline of the solid body passes through a frame pixel if the
     * surface one of its render pixels meets lies off the plane of the
     * surface its neighbour meets by more than this many render pixels ...
     */
    private static final double EDGE_GAP = 0.75;
    /** ... or if a surface in it crosses more depth than this many render pixels within one (it is seen edge-on). */
    private static final double EDGE_STEEP = 4;
    /** The footprint of the plane changes slowly: for the aura it is worked out anew every so many pixels. */
    private static final int AURA_FOOTPRINT_SPAN = 8;
    /** No pixel of the row in hand has set the footprint of the aura yet: far to the left of the frame. */
    private static final int NO_FOOTPRINT = -(1 << 20);
    /**
     * A triangle whose plane the middle ray of a render pixel meets at a shallower angle than this share of
     * the angle of its own ray is not followed to that ray.
     */
    private static final double EXTEND_FACING = 0.2;
    /** Nor is a surface followed further than this over the image, in image widths or heights. */
    private static final double EXTEND_REACH = 0.02;
    /** Surfaces shaded in one render pixel that are remembered for its other multisample positions. */
    private static final int REMEMBERED = 6;
    private static final int CHANNELS = 4;
    /** The render pixels on the diagonal of a frame pixel lie this many times further apart than neighbours. */
    private static final double DIAGONAL = Math.sqrt(2);
    /** Lowest sampling: one ray per frame pixel. */
    private static final int LOWEST = 1;
    /**
     * The footprint of the one shading of a frame pixel at the lowest
     * sampling, in render pixels: between the render pixel's (too sharp:
     * the engraving aliases) and the frame pixel's (too soft); measured
     * against the reference frames.
     */
    private static final double LOWEST_FOOTPRINT = DIAGONAL;
    /** The middles of neighbouring frame pixels lie this many render pixels apart. */
    private static final int FRAME_STEP = 2;

    private final ApparitionTracer tracer;
    private final ApparitionShader shader;
    private final double ownershipEdge;
    private final double[] samplePositions;
    private final int[] counts = new int[SAMPLES];
    private final double[] u = new double[SAMPLES * FRAGMENTS];
    private final double[] v = new double[SAMPLES * FRAGMENTS];
    private final double[] depth = new double[SAMPLES * FRAGMENTS];
    private final int[] shell = new int[SAMPLES * FRAGMENTS];
    private final double[] slopeX = new double[SAMPLES * FRAGMENTS];
    private final double[] slopeY = new double[SAMPLES * FRAGMENTS];
    private final double[] firstSlopeX = new double[SAMPLES];
    private final double[] firstSlopeY = new double[SAMPLES];
    private final double[] firstDepth = new double[SAMPLES];
    private final double[] planeU = new double[SAMPLES];
    private final double[] planeV = new double[SAMPLES];
    private final double[] dirX = new double[SAMPLES];
    private final double[] dirY = new double[SAMPLES];
    private final double[] dirZ = new double[SAMPLES];
    private final double[] planePoint = new double[2];
    private final boolean[] broken = new boolean[SAMPLES];
    private final int[] rememberedKey = new int[REMEMBERED];
    private final double[] rememberedLight = new double[REMEMBERED * CHANNELS];

    private ApparitionPose pose;
    private double invWidth;
    private double invHeight;
    private int frameWidth;
    /** Lowest sampling: what the middle rays of the row above, the row in hand and the row below met. */
    private Row above;
    private Row here;
    private Row below;

    ApparitionBody(ApparitionLook look, float[] across, Manifest manifest) {
        this.tracer = new ApparitionTracer(look, across, manifest);
        this.shader = new ApparitionShader(look, across);
        this.ownershipEdge = look.ownershipEdge;
        this.samplePositions = manifest.numbers("faces.filter.msaa", 2 * SAMPLES);
    }

    /**
     * The tracer of this thread, for whoever needs single rays (the dust).
     *
     * @return the tracer
     */
    ApparitionTracer tracer() {
        return this.tracer;
    }

    /**
     * Chooses how the artwork is filtered; see {@link ApparitionShader#setAnisotropic}.
     *
     * @param on true for the anisotropic rule
     */
    void setAnisotropic(boolean on) {
        this.shader.setAnisotropic(on);
    }

    /**
     * Draws the body of an apparition in a band of rows of its rectangle.
     *
     * @param newPose the apparition in this frame
     * @param layer the light layer of the frame
     * @param width the frame width
     * @param fromRow first frame row
     * @param toRow frame row after the last
     */
    void rows(ApparitionPose newPose, float[] layer, int width, int fromRow, int toRow) {
        this.pose = newPose;
        this.frameWidth = width;
        this.invWidth = 1 / newPose.width;
        this.invHeight = 1 / newPose.height;
        this.tracer.bind(newPose);
        this.shader.bind(newPose);
        ApparitionPose p = newPose;
        ApparitionMaps maps = p.maps;
        double lowest = p.presentFrom - OVERHANG_BELOW;
        double highest = p.presentTo + OVERHANG_ABOVE;
        boolean shared = p.ownFrom > 0 || p.ownTo < 1;
        if (p.samples == LOWEST) {
            lowest(layer, fromRow, toRow, shared);
            return;
        }
        for (int y = fromRow; y < toRow; y++) {
            double centreY = y + HALF;
            int auraFootprintAt = NO_FOOTPRINT;
            for (int x = p.x0; x < p.x1; x++) {
                // Where the ray through the middle of the pixel meets the image plane: is anything there at all?
                double centreX = x + HALF;
                plane(centreX, centreY);
                double centreU = this.planePoint[0];
                double centreV = this.planePoint[1];
                if (centreV < lowest || centreV > highest || !maps.mayHold(centreU, centreV, p.contentReach)) {
                    continue;
                }
                this.tracer.prime(centreX, centreY);
                this.shader.begin();
                double share;
                if (!maps.mayHoldBody(centreU, centreV, p.contentReach) && auraOnly(centreX, centreY)) {
                    // Nothing but aura can show here: it is smooth, and one sample in the middle stands for all.
                    if (x - auraFootprintAt >= AURA_FOOTPRINT_SPAN) {
                        flatFootprint(centreX, centreY);
                        auraFootprintAt = x;
                    }
                    this.shader.shade(this.tracer.u[0], this.tracer.v[0], this.tracer.depth[0], this.tracer.shell[0],
                            this.tracer.dirX, this.tracer.dirY, this.tracer.dirZ,
                            shared ? ownership(centreX) : 1, 1);
                    share = 1;
                }
                else {
                    auraFootprintAt = NO_FOOTPRINT;
                    share = solid(x, y, shared);
                    if (share == 0) {
                        continue;
                    }
                }
                lay(layer, LIGHT * (y * width + x), share);
            }
        }
    }

    /** Lays the light shaded for a frame pixel over what stands behind it: dst = src + dst * (1 - veil). */
    private void lay(float[] layer, int o, double share) {
        if (this.shader.red <= 0 && this.shader.green <= 0 && this.shader.blue <= 0 && this.shader.veil <= 0) {
            return;
        }
        float veil = (float) (this.shader.veil * share);
        float keep = 1f - veil;
        layer[o] = (float) (this.shader.red * share) + layer[o] * keep;
        layer[o + 1] = (float) (this.shader.green * share) + layer[o + 1] * keep;
        layer[o + 2] = (float) (this.shader.blue * share) + layer[o + 2] * keep;
        layer[o + 3] = veil + layer[o + 3] * keep;
    }

    /**
     * Draws a band of rows at the lowest sampling. The middle rays of the
     * rows are cast a row ahead, so that every pixel can be held against
     * the four around it.
     */
    private void lowest(float[] layer, int fromRow, int toRow, boolean shared) {
        ApparitionPose p = this.pose;
        if (this.above == null || this.above.state.length != this.frameWidth) {
            this.above = new Row(this.frameWidth);
            this.here = new Row(this.frameWidth);
            this.below = new Row(this.frameWidth);
        }
        double gap = EDGE_GAP * p.renderPixel * p.scale * FRAME_STEP;
        cast(this.above, fromRow - 1);
        cast(this.here, fromRow);
        for (int y = fromRow; y < toRow; y++) {
            cast(this.below, y + 1);
            Row row = this.here;
            double centreY = y + HALF;
            int auraFootprintAt = NO_FOOTPRINT;
            for (int x = p.x0; x < p.x1; x++) {
                if (row.state[x] == Row.EMPTY) {
                    continue;
                }
                double centreX = x + HALF;
                int k = x * FRAGMENTS;
                double share = 1;
                this.shader.begin();
                if (row.state[x] == Row.SOLID && !(joins(row, x, row, x - 1, gap) && joins(row, x, row, x + 1, gap)
                        && joins(row, x, this.above, x, gap) && joins(row, x, this.below, x, gap))) {
                    // The outline passes here: the render pixels of this frame pixel, as at reduced sampling.
                    auraFootprintAt = NO_FOOTPRINT;
                    this.tracer.prime(centreX, centreY);
                    share = solid(x, y, shared);
                    if (share == 0) {
                        continue;
                    }
                }
                else {
                    if (row.state[x] == Row.SOLID) {
                        auraFootprintAt = NO_FOOTPRINT;
                        middleFootprint(row, x);
                    }
                    else if (x - auraFootprintAt >= AURA_FOOTPRINT_SPAN) {
                        flatFootprint(centreX, centreY);
                        auraFootprintAt = x;
                    }
                    double own = shared ? ownership(centreX) : 1;
                    for (int f = 0; f < row.count[x]; f++) {
                        this.shader.shade(row.u[k + f], row.v[k + f], row.depth[k + f], row.shell[k + f], row.dirX[x],
                                row.dirY[x], row.dirZ[x], own, 1);
                    }
                }
                lay(layer, LIGHT * (y * this.frameWidth + x), share);
            }
            this.here = this.below;
            this.below = this.above;
            this.above = row;
        }
    }

    /** Casts the ray through the middle of every pixel of a frame row and keeps what it meets. */
    private void cast(Row row, int y) {
        ApparitionPose p = this.pose;
        ApparitionTracer ray = this.tracer;
        if (y < p.y0 || y >= p.y1) {
            Arrays.fill(row.state, p.x0, p.x1, Row.EMPTY);
            return;
        }
        double centreY = y + HALF;
        double lowest = p.presentFrom - OVERHANG_BELOW;
        double highest = p.presentTo + OVERHANG_ABOVE;
        double steep = EDGE_STEEP * p.renderPixel * p.scale;
        for (int x = p.x0; x < p.x1; x++) {
            double centreX = x + HALF;
            row.state[x] = Row.EMPTY;
            plane(centreX, centreY);
            double centreU = this.planePoint[0];
            double centreV = this.planePoint[1];
            if (centreV < lowest || centreV > highest || !p.maps.mayHold(centreU, centreV, p.contentReach)) {
                continue;
            }
            ray.prime(centreX, centreY);
            ray.trace(centreX, centreY);
            if (ray.count == 0) {
                continue;
            }
            boolean flat = ray.count == 1 && ray.shell[0] == ApparitionTracer.BOTH;
            row.state[x] = flat && !p.maps.mayHoldBody(centreU, centreV, p.contentReach) ? Row.AURA : Row.SOLID;
            row.count[x] = ray.count;
            row.dirX[x] = ray.dirX;
            row.dirY[x] = ray.dirY;
            row.dirZ[x] = ray.dirZ;
            // NaN marks a surface seen edge-on: it continues nothing.
            row.firstDepth[x] = ray.firstSlope > steep ? Double.NaN : ray.depth[0];
            int k = x * FRAGMENTS;
            for (int f = 0; f < ray.count; f++) {
                row.u[k + f] = ray.u[f];
                row.v[k + f] = ray.v[f];
                row.depth[k + f] = ray.depth[f];
                row.shell[k + f] = ray.shell[f];
                row.slopeX[k + f] = ray.slopeX[f];
                row.slopeY[k + f] = ray.slopeY[f];
            }
        }
    }

    /**
     * Whether the surfaces the middle rays of two frame pixels meet continue
     * one another: each lies on the plane of the other's triangle. A pixel
     * in which nothing shows continues everything.
     */
    private boolean joins(Row a, int xa, Row b, int xb, double gap) {
        if (xb < this.pose.x0 || xb >= this.pose.x1 || b.state[xb] == Row.EMPTY) {
            return true;
        }
        return Math.abs(followed(a, xa, b, xb) - b.firstDepth[xb]) <= gap
                && Math.abs(followed(b, xb, a, xa) - a.firstDepth[xa]) <= gap;
    }

    /** The view depth at which the middle ray of one frame pixel meets the plane of the first surface of another. */
    private static double followed(Row from, int xFrom, Row to, int xTo) {
        double sx = from.slopeX[xFrom * FRAGMENTS];
        double sy = from.slopeY[xFrom * FRAGMENTS];
        double here = from.dirZ[xFrom] - sx * from.dirX[xFrom] - sy * from.dirY[xFrom];
        double there = to.dirZ[xTo] - sx * to.dirX[xTo] - sy * to.dirY[xTo];
        return from.firstDepth[xFrom] * here / there;
    }

    /**
     * Sets the texture footprint of a frame pixel shaded once in its
     * middle: from where the middle rays of the pixels beside, above and
     * below it meet the near shell, or, where one of them does not, from
     * the triangle its own ray meets.
     */
    private void middleFootprint(Row row, int x) {
        ApparitionPose p = this.pose;
        int k = x * FRAGMENTS;
        double span = LOWEST_FOOTPRINT / (2 * FRAME_STEP);
        if (x > p.x0 && x + 1 < p.x1 && near(row, x - 1) && near(row, x + 1) && near(this.above, x)
                && near(this.below, x)) {
            this.shader.footprint((row.u[k + FRAGMENTS] - row.u[k - FRAGMENTS]) * span,
                    (row.v[k + FRAGMENTS] - row.v[k - FRAGMENTS]) * span,
                    (this.below.u[k] - this.above.u[k]) * span, (this.below.v[k] - this.above.v[k]) * span);
            return;
        }
        double sx = row.slopeX[k];
        double sy = row.slopeY[k];
        double dx = row.dirX[x];
        double dy = row.dirY[x];
        double along = row.dirZ[x] - sx * dx - sy * dy;
        double perColumn = (p.rayX[2] - sx * p.rayX[0] - sy * p.rayX[1]) / along;
        double perRow = (p.rayY[2] - sx * p.rayY[0] - sy * p.rayY[1]) / along;
        double scaleU = row.depth[k] * HALF * LOWEST_FOOTPRINT * this.invWidth;
        double scaleV = row.depth[k] * HALF * LOWEST_FOOTPRINT * this.invHeight;
        this.shader.footprint((p.rayX[0] - dx * perColumn) * scaleU, (p.rayX[1] - dy * perColumn) * scaleV,
                (p.rayY[0] - dx * perRow) * scaleU, (p.rayY[1] - dy * perRow) * scaleV);
    }

    /** Whether the middle ray of a frame pixel meets the near shell first. */
    private static boolean near(Row row, int x) {
        return row.state[x] != Row.EMPTY && (row.shell[x * FRAGMENTS] & ApparitionTracer.FRONT) != 0;
    }

    /** Whether the ray through the middle of a pixel meets nothing but the flat image plane. */
    private boolean auraOnly(double centreX, double centreY) {
        this.tracer.trace(centreX, centreY);
        return this.tracer.count == 1 && this.tracer.shell[0] == ApparitionTracer.BOTH;
    }

    /**
     * Shades a frame pixel in which the solid body may show, from its four
     * render pixels or, where the outline of the body crosses it, from their
     * sixteen multisample positions.
     *
     * @return the weight of one shaded sample in the pixel, or 0 if the pixel is empty
     */
    private double solid(int x, int y, boolean shared) {
        ApparitionTracer ray = this.tracer;
        // The first and the last render pixel lie on a diagonal of the frame pixel.
        ray.trace(x + SAMPLE_X[0], y + SAMPLE_Y[0]);
        keep(0, ray);
        ray.trace(x + SAMPLE_X[SAMPLES - 1], y + SAMPLE_Y[SAMPLES - 1]);
        keep(SAMPLES - 1, ray);
        boolean pair = this.pose.samples < SAMPLES && continues(0, SAMPLES - 1);
        if (!pair) {
            ray.trace(x + SAMPLE_X[1], y + SAMPLE_Y[1]);
            keep(1, ray);
            ray.trace(x + SAMPLE_X[2], y + SAMPLE_Y[2]);
            keep(2, ray);
        }
        int fragments = this.counts[0] + this.counts[SAMPLES - 1];
        boolean whole = this.counts[0] > 0 && (this.shell[0] & ApparitionTracer.FRONT) != 0
                && this.counts[SAMPLES - 1] > 0
                && (this.shell[(SAMPLES - 1) * FRAGMENTS] & ApparitionTracer.FRONT) != 0;
        if (!pair) {
            fragments += this.counts[1] + this.counts[2];
            whole &= this.counts[1] > 0 && (this.shell[FRAGMENTS] & ApparitionTracer.FRONT) != 0
                    && this.counts[2] > 0 && (this.shell[2 * FRAGMENTS] & ApparitionTracer.FRONT) != 0;
        }
        if (fragments == 0) {
            return 0;
        }
        if (pair) {
            // Reduced sampling: the two render pixels on the diagonal stand for the four.
            if (pairFootprint(whole)) {
                this.shader.share((this.u[0] + this.u[(SAMPLES - 1) * FRAGMENTS]) * HALF,
                        (this.v[0] + this.v[(SAMPLES - 1) * FRAGMENTS]) * HALF);
            }
            for (int s = 0; s < SAMPLES; s += SAMPLES - 1) {
                double own = shared ? ownership(x + SAMPLE_X[s]) : 1;
                for (int f = 0; f < this.counts[s]; f++) {
                    int k = s * FRAGMENTS + f;
                    this.shader.shade(this.u[k], this.v[k], this.depth[k], this.shell[k], this.dirX[s], this.dirY[s],
                            this.dirZ[s], own, 1);
                }
            }
            return HALF;
        }
        if (outlined()) {
            // The outline crosses this pixel. The render pixels it passes are shaded at their multisample
            // positions; the others are whole, and their one shading counts for all four of theirs.
            for (int s = 0; s < SAMPLES; s++) {
                double own = shared ? ownership(x + SAMPLE_X[s]) : 1;
                if (this.broken[s] && this.pose.samples == SAMPLES) {
                    multisampled(s, x + SAMPLE_X[s], y + SAMPLE_Y[s], own);
                }
                else {
                    for (int f = 0; f < this.counts[s]; f++) {
                        int k = s * FRAGMENTS + f;
                        whole(s, k, own);
                    }
                }
            }
            return 1.0 / (SAMPLES * SAMPLES);
        }
        if (footprint(whole)) {
            // One piece of surface: the widest lookups of the artwork are the same for the four samples.
            this.shader.share((this.u[0] + this.u[FRAGMENTS] + this.u[2 * FRAGMENTS] + this.u[3 * FRAGMENTS]) * QUARTER,
                    (this.v[0] + this.v[FRAGMENTS] + this.v[2 * FRAGMENTS] + this.v[3 * FRAGMENTS]) * QUARTER);
        }
        for (int s = 0; s < SAMPLES; s++) {
            double own = shared ? ownership(x + SAMPLE_X[s]) : 1;
            for (int f = 0; f < this.counts[s]; f++) {
                int k = s * FRAGMENTS + f;
                this.shader.shade(this.u[k], this.v[k], this.depth[k], this.shell[k], this.dirX[s], this.dirY[s],
                        this.dirZ[s], own, 1);
            }
        }
        return 1.0 / SAMPLES;
    }

    /**
     * Whether the surfaces two render pixels meet continue one another:
     * each lies on the plane of the other's triangle, and neither is seen
     * edge-on.
     */
    private boolean continues(int a, int b) {
        double gap = EDGE_GAP * this.pose.renderPixel * this.pose.scale * DIAGONAL;
        return Math.abs(extended(a, b) - this.firstDepth[b]) <= gap
                && Math.abs(extended(b, a) - this.firstDepth[a]) <= gap;
    }

    /**
     * Sets the texture footprint of a frame pixel from the two render
     * pixels on its diagonal: the plane's own footprint, scaled by how much
     * faster the texture coordinate moves between the two fragments than
     * between where their rays meet the plane.
     *
     * @return true if the two fragments lie on one piece of the near shell
     */
    private boolean pairFootprint(boolean whole) {
        int last = SAMPLES - 1;
        double du = this.planeU[last] - this.planeU[0];
        double dv = this.planeV[last] - this.planeV[0];
        // On the flat plane u runs with x and v against y; the diagonal moves one render pixel in each.
        double dudx = du;
        double dvdy = dv;
        boolean coherent = false;
        if (whole) {
            double fu = this.u[last * FRAGMENTS] - this.u[0];
            double fv = this.v[last * FRAGMENTS] - this.v[0];
            double flat = du * du + dv * dv;
            double bent = fu * fu + fv * fv;
            if (bent <= FOOTPRINT_TRUST * FOOTPRINT_TRUST * flat) {
                dudx = fu;
                dvdy = fv;
                coherent = true;
            }
        }
        this.shader.footprint(dudx, 0, 0, dvdy);
        return coherent;
    }

    /**
     * Shades a fragment of a render pixel that no outline crosses, in a
     * frame pixel that one does cross: once, with the footprint of its own
     * triangle, counting for the render pixel's four multisample positions.
     */
    private void whole(int sample, int fragment, double own) {
        ApparitionPose p = this.pose;
        double sx = this.slopeX[fragment];
        double sy = this.slopeY[fragment];
        double dx = this.dirX[sample];
        double dy = this.dirY[sample];
        double dz = this.dirZ[sample];
        double along = dz - sx * dx - sy * dy;
        double perColumn = (p.rayX[2] - sx * p.rayX[0] - sy * p.rayX[1]) / along;
        double perRow = (p.rayY[2] - sx * p.rayY[0] - sy * p.rayY[1]) / along;
        double scaleU = this.depth[fragment] * HALF * this.invWidth;
        double scaleV = this.depth[fragment] * HALF * this.invHeight;
        this.shader.footprint((p.rayX[0] - dx * perColumn) * scaleU, (p.rayX[1] - dy * perColumn) * scaleV,
                (p.rayY[0] - dx * perRow) * scaleU, (p.rayY[1] - dy * perRow) * scaleV);
        this.shader.shade(this.u[fragment], this.v[fragment], this.depth[fragment], this.shell[fragment], dx, dy, dz,
                own, SAMPLES);
    }

    /** Keeps what the tracer found for one render pixel. */
    private void keep(int sample, ApparitionTracer from) {
        this.counts[sample] = from.count;
        this.planeU[sample] = from.planeU;
        this.planeV[sample] = from.planeV;
        this.dirX[sample] = from.dirX;
        this.dirY[sample] = from.dirY;
        this.dirZ[sample] = from.dirZ;
        // Where nothing is met the ray counts as meeting the flat plane.
        this.firstDepth[sample] = from.count > 0 ? from.depth[0] : from.planeDepth;
        this.firstSlopeX[sample] = from.count > 0 ? from.slopeX[0] : 0;
        this.firstSlopeY[sample] = from.count > 0 ? from.slopeY[0] : 0;
        if (from.count > 0 && from.firstSlope > EDGE_STEEP * this.pose.renderPixel * this.pose.scale) {
            this.firstDepth[sample] = Double.NaN;
        }
        int k = sample * FRAGMENTS;
        for (int f = 0; f < from.count; f++) {
            this.u[k + f] = from.u[f];
            this.v[k + f] = from.v[f];
            this.depth[k + f] = from.depth[f];
            this.shell[k + f] = from.shell[f];
            this.slopeX[k + f] = from.slopeX[f];
            this.slopeY[k + f] = from.slopeY[f];
        }
    }

    /**
     * Whether the outline of the solid body passes through the frame pixel
     * in hand: whether one of its render pixels meets a surface seen nearly
     * edge-on, or two neighbouring ones meet surfaces that do not continue
     * one another (each lies off the plane of the other's triangle).
     */
    private boolean outlined() {
        double gap = EDGE_GAP * this.pose.renderPixel * this.pose.scale;
        boolean any = false;
        for (int s = 0; s < SAMPLES; s++) {
            this.broken[s] = false;
        }
        for (int pair = 0; pair < NEIGHBOURS.length; pair += 2) {
            int a = NEIGHBOURS[pair];
            int b = NEIGHBOURS[pair + 1];
            // NaN marks a surface seen edge-on; the comparisons below are false for it, hence the negation.
            if (!(Math.abs(extended(a, b) - this.firstDepth[b]) <= gap
                    && Math.abs(extended(b, a) - this.firstDepth[a]) <= gap)) {
                this.broken[a] = true;
                this.broken[b] = true;
                any = true;
            }
        }
        return any;
    }

    /** The view depth at which the ray of one render pixel meets the plane of the first surface of another. */
    private double extended(int from, int to) {
        double sx = this.firstSlopeX[from];
        double sy = this.firstSlopeY[from];
        double here = this.dirZ[from] - sx * this.dirX[from] - sy * this.dirY[from];
        double there = this.dirZ[to] - sx * this.dirX[to] - sy * this.dirY[to];
        return this.firstDepth[from] * here / there;
    }

    /**
     * Shades one render pixel as the runtime does under multisampling: each
     * of its four multisample positions is covered by the surfaces a ray
     * through it meets; each surface is shaded once, in the middle of the
     * render pixel, on the plane of its triangle, with the texture footprint
     * of that triangle.
     */
    private void multisampled(int sample, double centreX, double centreY, double own) {
        ApparitionPose p = this.pose;
        ApparitionTracer ray = this.tracer;
        ApparitionShader paint = this.shader;
        double cx = this.dirX[sample];
        double cy = this.dirY[sample];
        double cz = this.dirZ[sample];
        int remembered = 0;
        for (int m = 0; m < SAMPLES; m++) {
            ray.trace(centreX + HALF * this.samplePositions[2 * m], centreY + HALF * this.samplePositions[2 * m + 1]);
            for (int f = 0; f < ray.count; f++) {
                int key = ray.triangle[f] * CHANNELS + ray.shell[f];
                int found = -1;
                for (int k = 0; k < remembered && found < 0; k++) {
                    if (this.rememberedKey[k] == key) {
                        found = k;
                    }
                }
                if (found >= 0) {
                    int o = found * CHANNELS;
                    paint.red += this.rememberedLight[o];
                    paint.green += this.rememberedLight[o + 1];
                    paint.blue += this.rememberedLight[o + 2];
                    paint.veil += this.rememberedLight[o + 3];
                    continue;
                }
                // Follow the plane of the triangle to the ray through the middle of the render pixel.
                double sx = ray.slopeX[f];
                double sy = ray.slopeY[f];
                double here = ray.dirZ - sx * ray.dirX - sy * ray.dirY;
                double there = cz - sx * cx - sy * cy;
                double atU = ray.u[f];
                double atV = ray.v[f];
                double atDepth = ray.depth[f];
                double dx = ray.dirX;
                double dy = ray.dirY;
                double dz = ray.dirZ;
                double along = here;
                if (Math.abs(there) > EXTEND_FACING * Math.abs(here)) {
                    double middle = atDepth * here / there;
                    double du = (middle * cx - atDepth * dx) * this.invWidth;
                    double dv = (middle * cy - atDepth * dy) * this.invHeight;
                    if (Math.abs(du) <= EXTEND_REACH && Math.abs(dv) <= EXTEND_REACH) {
                        atU += du;
                        atV += dv;
                        atDepth = middle;
                        dx = cx;
                        dy = cy;
                        dz = cz;
                        along = there;
                    }
                }
                // How fast the texture coordinate moves over this triangle from one render pixel to the next.
                double perColumn = (p.rayX[2] - sx * p.rayX[0] - sy * p.rayX[1]) / along;
                double perRow = (p.rayY[2] - sx * p.rayY[0] - sy * p.rayY[1]) / along;
                double scaleU = atDepth * HALF * this.invWidth;
                double scaleV = atDepth * HALF * this.invHeight;
                paint.footprint((p.rayX[0] - dx * perColumn) * scaleU, (p.rayX[1] - dy * perColumn) * scaleV,
                        (p.rayY[0] - dx * perRow) * scaleU, (p.rayY[1] - dy * perRow) * scaleV);
                double red = paint.red;
                double green = paint.green;
                double blue = paint.blue;
                double veil = paint.veil;
                paint.shade(atU, atV, atDepth, ray.shell[f], dx, dy, dz, own, 1);
                if (remembered < REMEMBERED) {
                    int o = remembered * CHANNELS;
                    this.rememberedKey[remembered++] = key;
                    this.rememberedLight[o] = paint.red - red;
                    this.rememberedLight[o + 1] = paint.green - green;
                    this.rememberedLight[o + 2] = paint.blue - blue;
                    this.rememberedLight[o + 3] = paint.veil - veil;
                }
            }
        }
    }

    /**
     * Sets the texture footprint of the pixel in hand: how fast the texture
     * coordinate moves from one render pixel to the next. From the first
     * fragments of its four render pixels where they all lie on the near
     * shell and agree with one another (the GPU differences the same four),
     * otherwise from where their rays meet the image plane.
     *
     * @return true if the footprint was taken from the fragments: the four samples lie on one piece of surface
     */
    private boolean footprint(boolean whole) {
        double[] pu = this.planeU;
        double[] pv = this.planeV;
        double dudx = ((pu[1] - pu[0]) + (pu[3] - pu[2])) * HALF;
        double dvdx = ((pv[1] - pv[0]) + (pv[3] - pv[2])) * HALF;
        double dudy = ((pu[2] - pu[0]) + (pu[3] - pu[1])) * HALF;
        double dvdy = ((pv[2] - pv[0]) + (pv[3] - pv[1])) * HALF;
        boolean coherent = false;
        if (whole) {
            int b = FRAGMENTS;
            int c = 2 * FRAGMENTS;
            int d = 3 * FRAGMENTS;
            double ux = ((this.u[b] - this.u[0]) + (this.u[d] - this.u[c])) * HALF;
            double vx = ((this.v[b] - this.v[0]) + (this.v[d] - this.v[c])) * HALF;
            double uy = ((this.u[c] - this.u[0]) + (this.u[d] - this.u[b])) * HALF;
            double vy = ((this.v[c] - this.v[0]) + (this.v[d] - this.v[b])) * HALF;
            double flat = dudx * dudx + dvdx * dvdx + dudy * dudy + dvdy * dvdy;
            double bent = ux * ux + vx * vx + uy * uy + vy * vy;
            if (bent <= FOOTPRINT_TRUST * FOOTPRINT_TRUST * flat) {
                dudx = ux;
                dvdx = vx;
                dudy = uy;
                dvdy = vy;
                coherent = true;
            }
        }
        this.shader.footprint(dudx, dvdx, dudy, dvdy);
        return coherent;
    }

    /** Sets the texture footprint of the flat image plane around a frame position. */
    private void flatFootprint(double px, double py) {
        plane(px, py);
        double u0 = this.planePoint[0];
        double v0 = this.planePoint[1];
        plane(px + 1, py);
        double dudx = (this.planePoint[0] - u0) * HALF;
        double dvdx = (this.planePoint[1] - v0) * HALF;
        plane(px, py + 1);
        this.shader.footprint(dudx, dvdx, (this.planePoint[0] - u0) * HALF, (this.planePoint[1] - v0) * HALF);
    }

    /** Where the ray through a frame position meets the image plane, the ripple of the shell left aside. */
    private void plane(double px, double py) {
        ApparitionPose p = this.pose;
        double dz = p.ray0[2] + px * p.rayX[2] + py * p.rayY[2];
        double t = -p.eyeZ / dz;
        this.planePoint[0] = (p.eyeX + t * (p.ray0[0] + px * p.rayX[0] + py * p.rayY[0])) * this.invWidth + HALF;
        this.planePoint[1] = (p.eyeY + t * (p.ray0[1] + px * p.rayX[1] + py * p.rayY[1])) * this.invHeight;
    }

    /** The ownership window at a frame position: 1 inside, fading to 0 over its edge on either side. */
    private double ownership(double px) {
        double at = px / this.frameWidth;
        return ApparitionMath.smoothstep(this.pose.ownFrom, this.pose.ownFrom + this.ownershipEdge, at)
                * (1 - ApparitionMath.smoothstep(this.pose.ownTo - this.ownershipEdge, this.pose.ownTo, at));
    }

    /** What the rays through the middles of the pixels of one frame row met: lowest sampling. */
    private static final class Row {
        /** Nothing shows in the pixel. */
        private static final byte EMPTY = 0;
        /** Nothing but the flat image plane with the aura of the figure. */
        private static final byte AURA = 1;
        /** The body, or the plane close to it. */
        private static final byte SOLID = 2;

        private final byte[] state;
        private final int[] count;
        private final double[] dirX;
        private final double[] dirY;
        private final double[] dirZ;
        private final double[] firstDepth;
        private final double[] u;
        private final double[] v;
        private final double[] depth;
        private final int[] shell;
        private final double[] slopeX;
        private final double[] slopeY;

        Row(int width) {
            this.state = new byte[width];
            this.count = new int[width];
            this.dirX = new double[width];
            this.dirY = new double[width];
            this.dirZ = new double[width];
            this.firstDepth = new double[width];
            this.u = new double[width * FRAGMENTS];
            this.v = new double[width * FRAGMENTS];
            this.depth = new double[width * FRAGMENTS];
            this.shell = new int[width * FRAGMENTS];
            this.slopeX = new double[width * FRAGMENTS];
            this.slopeY = new double[width * FRAGMENTS];
        }
    }
}
