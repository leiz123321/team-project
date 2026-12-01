package view.stage;

/**
 * How one apparition stands in one frame: everything {@code updateMirages}
 * of the 3D runtime sets before it draws (place, sway, thickness, rise
 * window, flicker, ownership window), the view rays of the frame expressed in
 * the frame of the image, and tables of the terms that depend only on the
 * height in the image or only on the clock, so that the per-pixel work is
 * lookups.
 *
 * <p>The image stands in its own frame: x across (0 in the middle), y up
 * from the foot, z toward the viewer; one unit is one metre of an unscaled
 * figure. A point of that frame lies in the world at
 * {@code root + scale * turnY(sway) * point}.
 */
final class ApparitionPose {
    /** Rows of the tables over the height of the image. */
    static final int ROWS = 512;
    /** Table over the height: ripple of the geometry, the part that does not vary across the image, metres. */
    static final int V_RIPPLE = 0;
    /** Ripple, the factor of cos(5u). */
    static final int V_RIPPLE_COS = 1;
    /** Ripple, the factor of sin(5u). */
    static final int V_RIPPLE_SIN = 2;
    /** Shimmer of the picture, the part that does not vary across the image. */
    static final int V_WAVE = 3;
    /** Shimmer, the factor of cos(6u). */
    static final int V_WAVE_COS = 4;
    /** Shimmer, the factor of sin(6u). */
    static final int V_WAVE_SIN = 5;
    /** Amplitude of the sideways shift of the picture, unsettled band included. */
    static final int V_SHIFT = 6;
    /** Amplitude of the vertical wobble of the picture. */
    static final int V_DROP = 7;
    /** Gain of the envelope in the unsettled band under the rising front. */
    static final int V_GAIN = 8;
    /** Presence without the dissolve: rise window times rising front. */
    static final int V_RISEN = 9;
    /** Presence with the dissolve seam but without its wobble. */
    static final int V_EXIST = 10;
    /** Fade toward the top border of the image. */
    static final int V_EDGE = 11;
    /** Values per row of the height table. */
    static final int V_STRIDE = 12;

    /** Columns of the static table across the image. */
    static final int COLUMNS = 256;
    /** Table across the image: cos(5u), for the ripple. */
    static final int U_COS_RIPPLE = 0;
    /** sin(5u). */
    static final int U_SIN_RIPPLE = 1;
    /** cos(6u), for the shimmer. */
    static final int U_COS_WAVE = 2;
    /** sin(6u). */
    static final int U_SIN_WAVE = 3;
    /** cos(8u), for the vertical wobble. */
    static final int U_COS_DROP = 4;
    /** sin(8u). */
    static final int U_SIN_DROP = 5;
    /** Fade toward the left and right borders. */
    static final int U_EDGE = 6;
    /** Values per column of the table across the image. */
    static final int U_STRIDE = 7;

    /** Nodes of the mist lattice across the image. */
    static final int FOG_COLUMNS = 96;
    /** Nodes of the mist lattice up the image. */
    static final int FOG_ROWS = 128;

    private static final int FOG_STRIDE = FOG_COLUMNS + 1;
    private static final int WAVES = ApparitionLook.DRIFT.length;
    private static final double HALF = 0.5;
    private static final double QUARTER_TURN = Math.PI / 2;
    /** Wobble of the dissolve seam reaches at most half its amplitude either way. */
    private static final double WOBBLE_REACH = 0.5;
    /** Rows of the image kept beyond the part that is present, as a fraction of its height. */
    private static final double PRESENCE_MARGIN = 0.01;
    /** Largest sideways ripple of the geometry, metres, for the bounds of the image on screen. */
    private static final double RIPPLE_REACH = (ApparitionLook.RIPPLE_BASE + ApparitionLook.RIPPLE_BOTTOM)
            * (1 + ApparitionLook.RIPPLE_FINE);
    private static final int BOX_CORNERS = 8;
    private static final int RECT_CORNERS = 4;
    /** Texels around a lookup that the filters of the shader reach besides the shift of the picture. */
    private static final double FILTER_REACH = 5;
    private static final float[] BOTTOM = buildPower(ApparitionLook.RIPPLE_BOTTOM_POWER);
    private static final float[] LOW = buildPower(ApparitionLook.LOW_POWER);

    // -- Which apparition and when ----------------------------------------------
    int slot;
    int kind;
    ApparitionMaps maps;
    double phase;
    /** The stage clock wrapped to the apparition period: the runtime's uTime. */
    double time;
    /** time * pi / 2 + phase: the angle every periodic term of the shaders is built from. */
    double clock;
    double birth;
    double dissolve;
    double flicker;
    /** The opacity of the manifest times the highlight gain. */
    double opacity;
    /** birth * (1 - dissolve), times the highlight gain: strength of the beam. */
    double strength;
    double gain;

    // -- Where it stands ----------------------------------------------------------
    double rootX;
    double rootY;
    double rootZ;
    double scale;
    double sink;
    /** Width of the unscaled image plane, metres. */
    double width;
    /** Height of the unscaled image plane, metres. */
    double height;
    /** Depth of relief height 1 on the front shell, in the image's own frame. */
    double thickness;
    double swayCos;
    double swaySin;
    double riseFrom;
    double riseTo;
    double crest;
    /** Dissolve seam without its wobble. */
    double seam;
    double ownFrom;
    double ownTo;

    // -- The view in the frame of the image ---------------------------------------
    /** Camera position. */
    double eyeX;
    double eyeY;
    double eyeZ;
    /** Direction of the view ray through frame position (px, py): ray0 + px * rayX + py * rayY. */
    final double[] ray0 = new double[3];
    final double[] rayX = new double[3];
    final double[] rayY = new double[3];
    /** The lamp over the table. */
    double lampX;
    double lampY;
    double lampZ;
    /** Mip level of the figure mask where the image plane is seen in the middle of its rectangle. */
    double skinMaskLevel;
    /** Render pixels shaded per frame pixel away from the outline of the body: 4 as the runtime, or 2. */
    int samples = ApparitionBody.SAMPLES;
    /** Whether the view runs steeper against the image plane than the reach map of the shell allows for. */
    boolean steep;
    /** What one render pixel of the runtime (half a frame pixel) spans at the image, in metres of its own frame. */
    double renderPixel;
    /** The view depth the flat image plane crosses within one render pixel, in the middle of the rectangle. */
    double planeSlope;

    // -- Where it shows on screen ----------------------------------------------------
    int x0;
    int y0;
    int x1;
    int y1;
    /** The part of the image that is present at all, up the image. */
    double presentFrom;
    double presentTo;
    /** How far around a point the content map must be asked, in blocks. */
    int contentReach;
    /** sin and cos of the clock, for the vertical wobble sin(clock + 8u). */
    double clockSin;
    double clockCos;
    /** Sideways drift of the echo at this clock. */
    double echoDrift;

    final float[] rows = new float[(ROWS + 2) * V_STRIDE];
    final float[] density = new float[FOG_STRIDE * (FOG_ROWS + 1)];
    final float[] wobble = new float[FOG_STRIDE * (FOG_ROWS + 1)];
    private final double[] sinAcross = new double[WAVES * FOG_STRIDE];
    private final double[] cosAcross = new double[WAVES * FOG_STRIDE];
    private final double[] sinUp = new double[WAVES * (FOG_ROWS + 1)];
    private final double[] cosUp = new double[WAVES * (FOG_ROWS + 1)];
    private final double[] pattern = new double[FOG_STRIDE * (FOG_ROWS + 1)];
    private final double[] point = new double[2];

    /**
     * Builds the table across the image: the sines and cosines of the terms
     * that lean across it, and the fade toward its left and right borders.
     * It does not change from frame to frame.
     *
     * @param look the constants of the apparition
     * @return {@code (COLUMNS + 2) * U_STRIDE} values
     */
    static float[] buildAcross(ApparitionLook look) {
        float[] table = new float[(COLUMNS + 2) * U_STRIDE];
        for (int i = 0; i <= COLUMNS + 1; i++) {
            double u = Math.min(1.0, i / (double) COLUMNS);
            int k = i * U_STRIDE;
            table[k + U_COS_RIPPLE] = (float) Math.cos(ApparitionLook.RIPPLE_FINE_ACROSS * u);
            table[k + U_SIN_RIPPLE] = (float) Math.sin(ApparitionLook.RIPPLE_FINE_ACROSS * u);
            table[k + U_COS_WAVE] = (float) Math.cos(ApparitionLook.WAVES_FINE_ACROSS * u);
            table[k + U_SIN_WAVE] = (float) Math.sin(ApparitionLook.WAVES_FINE_ACROSS * u);
            table[k + U_COS_DROP] = (float) Math.cos(ApparitionLook.DROP_ACROSS * u);
            table[k + U_SIN_DROP] = (float) Math.sin(ApparitionLook.DROP_ACROSS * u);
            table[k + U_EDGE] = (float) (ApparitionMath.smoothstep(0, look.edgeLeft, u)
                    * ApparitionMath.smoothstep(0, look.edgeRight, 1 - u));
        }
        return table;
    }

    private static float[] buildPower(double exponent) {
        float[] table = new float[ROWS + 2];
        for (int i = 0; i <= ROWS + 1; i++) {
            table[i] = (float) Math.pow(Math.max(0, 1 - i / (double) ROWS), exponent);
        }
        return table;
    }

    /**
     * Sets the pose of an apparition for a frame.
     *
     * @param state the apparition as the stage tracks it
     * @param pack the asset pack
     * @param look the constants of the apparition
     * @param periodic the clock formulas
     * @param stageTime the stage clock of the frame
     */
    void place(ApparitionState state, StagePack pack, ApparitionLook look, ApparitionClock periodic,
               double stageTime) {
        this.slot = state.slot().ordinal();
        SlotInfo info = pack.slot(this.slot);
        this.kind = pack.kindOf(state.cardId());
        this.maps = pack.apparition(state.cardId());
        this.phase = info.apparitionPhase();
        this.time = periodic.wrap(stageTime);
        this.clock = this.time * QUARTER_TURN + this.phase;
        this.clockSin = Math.sin(this.clock);
        this.clockCos = Math.cos(this.clock);
        this.echoDrift = ApparitionLook.ECHO_DRIFT * Math.sin(this.clock + ApparitionLook.ECHO_DRIFT_PHASE);
        this.birth = state.birth();
        this.dissolve = state.dissolve();
        this.flicker = state.flicker();
        this.gain = state.gain();
        this.opacity = look.opacity * this.gain;
        this.strength = this.birth * (1 - this.dissolve) * this.gain;

        // The place: the rest root of a full figure, floating, lowered while being born, never under the
        // cloth; a bust is then lowered by its sink and scaled about that root.
        this.scale = info.apparitionScale(this.kind);
        this.sink = info.apparitionSink(this.kind);
        this.width = info.apparitionWidth();
        this.height = info.apparitionHeight();
        double[] rest = info.apparitionRoot();
        double floating = periodic.floatOffset(stageTime, this.phase);
        this.rootX = rest[0];
        this.rootY = Math.max(info.position()[1] + ApparitionLook.ROOT_FLOOR,
                rest[1] + floating * this.birth - (1 - this.birth) * look.birthDrop) - this.sink;
        this.rootZ = rest[2];
        double sway = periodic.sway(stageTime, this.phase);
        this.swayCos = Math.cos(sway);
        this.swaySin = Math.sin(sway);
        this.thickness = this.width * look.reliefDepth
                * ColorMath.smooth((this.birth - look.birthSwell) / (1 - look.birthSwell));
        double[] rise = info.apparitionRise(this.kind);
        this.riseFrom = rise[0];
        this.riseTo = rise[1];
        this.crest = ColorMath.mix(this.riseFrom + look.crestFrom, look.crestTo, this.birth);
        this.seam = ColorMath.mix(look.seamFrom, this.riseFrom + look.seamTo, this.dissolve);
        this.ownFrom = -1;
        this.ownTo = 2;

        this.presentFrom = this.riseFrom;
        this.presentTo = Math.min(1, this.crest);
        if (this.dissolve > 0) {
            this.presentTo = Math.min(this.presentTo, this.seam + look.wobble * WOBBLE_REACH);
        }
        // How far the picture can be shifted from where a ray meets the image, in texels of the maps.
        double unsettled = 1 + (1 - this.birth) * look.newbornShift + this.dissolve * look.dissolveShift;
        double reach = (ApparitionLook.SHIFT_BASE + ApparitionLook.SHIFT_LOW) * (1 + ApparitionLook.WAVES_FINE)
                * unsettled * this.maps.width() + FILTER_REACH;
        this.contentReach = Math.max(1, Math.min(ApparitionMaps.CONTENT_REACH,
                (int) Math.ceil(reach / ApparitionMaps.CONTENT_BLOCK)));
    }

    /**
     * The centre of the image as the ownership windows measure it: the root
     * of this frame raised by half the unscaled image height, projected; its
     * horizontal position as a fraction of the frame width.
     *
     * @param camera the game camera
     * @return the position, 0 at the left edge of the frame and 1 at the right
     */
    double centreOnScreen(Camera camera) {
        camera.project(this.rootX, this.rootY + this.height * HALF, this.rootZ, this.point);
        return this.point[0] / camera.width();
    }

    /**
     * Expresses the view in the frame of the image, finds the rectangle of
     * the frame the image can show in, and fills the tables of the frame.
     *
     * @param camera the game camera
     * @param look the constants of the apparition
     */
    void prepare(Camera camera, ApparitionLook look) {
        double invScale = 1 / this.scale;
        double cx = camera.position(0) - this.rootX;
        double cy = camera.position(1) - this.rootY;
        double cz = camera.position(2) - this.rootZ;
        this.eyeX = (this.swayCos * cx - this.swaySin * cz) * invScale;
        this.eyeY = cy * invScale;
        this.eyeZ = (this.swaySin * cx + this.swayCos * cz) * invScale;
        double[] basis = camera.rayBasis();
        toLocal(basis, 0, invScale, this.ray0);
        toLocal(basis, 3, invScale, this.rayX);
        toLocal(basis, 2 * 3, invScale, this.rayY);
        double lx = look.lamp[0] - this.rootX;
        double ly = look.lamp[1] - this.rootY;
        double lz = look.lamp[2] - this.rootZ;
        this.lampX = (this.swayCos * lx - this.swaySin * lz) * invScale;
        this.lampY = ly * invScale;
        this.lampZ = (this.swaySin * lx + this.swayCos * lz) * invScale;

        bounds(camera, look);
        double midX = (this.x0 + this.x1) * HALF;
        double midY = (this.y0 + this.y1) * HALF;
        double depth = -this.eyeZ / (this.ray0[2] + midX * this.rayX[2] + midY * this.rayY[2]);
        this.steep = false;
        for (int corner = 0; corner < RECT_CORNERS; corner++) {
            double px = (corner & 1) == 0 ? this.x0 : this.x1;
            double py = (corner & 2) == 0 ? this.y0 : this.y1;
            double dx = this.ray0[0] + px * this.rayX[0] + py * this.rayY[0];
            double dy = this.ray0[1] + px * this.rayX[1] + py * this.rayY[1];
            double dz = this.ray0[2] + px * this.rayX[2] + py * this.rayY[2];
            // The reach map counts on rays that come from above and in front, no steeper than its limits.
            this.steep |= dz >= 0 || dy > 0 || Math.abs(dx) > ApparitionMaps.REACH_ACROSS * -dz
                    || -dy > ApparitionMaps.REACH_UP * -dz;
        }
        this.renderPixel = Math.abs(this.rayY[1]) * depth * HALF;
        double towardLens = this.ray0[2] + midX * this.rayX[2] + midY * this.rayY[2];
        this.planeSlope = Math.max(Math.abs(this.rayX[2]), Math.abs(this.rayY[2])) * HALF * depth
                / Math.abs(towardLens);
        // One render pixel is half a frame pixel; on the plane it spans this many texels of the mask.
        double texelsAcross = Math.abs(this.rayX[0]) * depth * HALF / this.width * this.maps.width();
        double texelsUp = Math.abs(this.rayY[1]) * depth * HALF / this.height * this.maps.height();
        this.skinMaskLevel = ApparitionMath.log2(Math.max(texelsAcross, texelsUp));

        fillRows(look);
        fillDensity();
        if (this.dissolve > 0) {
            fillWobble(look);
        }
    }

    private void toLocal(double[] basis, int offset, double invScale, double[] out) {
        double x = basis[offset];
        double z = basis[offset + 2];
        out[0] = (this.swayCos * x - this.swaySin * z) * invScale;
        out[1] = basis[offset + 1] * invScale;
        out[2] = (this.swaySin * x + this.swayCos * z) * invScale;
    }

    /** The frame rectangle around the part of the body that is present, its relief and its ripple included. */
    private void bounds(Camera camera, ApparitionLook look) {
        double halfWidth = this.width * HALF + RIPPLE_REACH * (1 + look.rippleBirth + look.rippleDissolve);
        double low = Math.max(0, this.presentFrom - PRESENCE_MARGIN) * this.height;
        double high = Math.min(1, this.presentTo + PRESENCE_MARGIN) * this.height;
        double near = this.thickness * this.maps.shellPeak();
        double far = -look.reliefBack * near;
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int corner = 0; corner < BOX_CORNERS; corner++) {
            double x = (corner & 1) == 0 ? -halfWidth : halfWidth;
            double y = (corner & 2) == 0 ? low : high;
            double z = (corner & 2 * 2) == 0 ? far : near;
            camera.project(this.rootX + this.scale * (this.swayCos * x + this.swaySin * z),
                    this.rootY + this.scale * y,
                    this.rootZ + this.scale * (-this.swaySin * x + this.swayCos * z), this.point);
            minX = Math.min(minX, this.point[0]);
            maxX = Math.max(maxX, this.point[0]);
            minY = Math.min(minY, this.point[1]);
            maxY = Math.max(maxY, this.point[1]);
        }
        // Outside its ownership window an image shows nothing.
        minX = Math.max(minX, this.ownFrom * camera.width());
        maxX = Math.min(maxX, this.ownTo * camera.width());
        this.x0 = Math.max(0, (int) Math.floor(minX) - 1);
        this.y0 = Math.max(0, (int) Math.floor(minY) - 1);
        this.x1 = Math.min(camera.width(), (int) Math.ceil(maxX) + 1);
        this.y1 = Math.min(camera.height(), (int) Math.ceil(maxY) + 1);
        if (this.presentTo <= this.presentFrom) {
            this.x1 = this.x0;
            this.y1 = this.y0;
        }
    }

    /** The terms that depend only on the height in the image, at this clock. */
    private void fillRows(ApparitionLook look) {
        double unstable = 1 + (1 - this.birth) * look.rippleBirth + this.dissolve * look.rippleDissolve;
        for (int i = 0; i <= ROWS + 1; i++) {
            double v = Math.min(1.0, i / (double) ROWS);
            int k = i * V_STRIDE;
            double amplitude = (ApparitionLook.RIPPLE_BASE + ApparitionLook.RIPPLE_BOTTOM * BOTTOM[i]) * unstable;
            double fine = ApparitionLook.RIPPLE_FINE_WAVES * v - 2 * this.clock;
            this.rows[k + V_RIPPLE] = (float) (amplitude * ApparitionMath.sin(ApparitionLook.RIPPLE_WAVES * v
                    - this.clock));
            this.rows[k + V_RIPPLE_COS] = (float) (amplitude * ApparitionLook.RIPPLE_FINE * ApparitionMath.sin(fine));
            this.rows[k + V_RIPPLE_SIN] = (float) (amplitude * ApparitionLook.RIPPLE_FINE * ApparitionMath.cos(fine));

            double shimmer = ApparitionLook.WAVES_FINE_UP * v - 2 * this.clock;
            this.rows[k + V_WAVE] = (float) ApparitionMath.sin(ApparitionLook.WAVES * v - this.clock);
            this.rows[k + V_WAVE_COS] = (float) (ApparitionLook.WAVES_FINE * ApparitionMath.sin(shimmer));
            this.rows[k + V_WAVE_SIN] = (float) (ApparitionLook.WAVES_FINE * ApparitionMath.cos(shimmer));

            // The signal is unsettled only in the band just under the rising front.
            double newborn = ApparitionMath.smoothstep(this.crest - look.newbornFrom, this.crest - look.newbornTo, v)
                    * (1 - this.birth);
            this.rows[k + V_SHIFT] = (float) ((ApparitionLook.SHIFT_BASE + LOW[i] * ApparitionLook.SHIFT_LOW)
                    * (1 + newborn * look.newbornShift + this.dissolve * look.dissolveShift));
            this.rows[k + V_DROP] = (float) (ApparitionLook.DROP * LOW[i]);
            this.rows[k + V_GAIN] = (float) (1 + look.newbornGain * newborn);

            double risen = ApparitionMath.smoothstep(this.riseFrom, this.riseTo, v)
                    * (1 - ApparitionMath.smoothstep(this.crest - look.front, this.crest, v));
            this.rows[k + V_RISEN] = (float) risen;
            this.rows[k + V_EXIST] = (float) (risen * (1 - ApparitionMath.smoothstep(this.seam - look.seamWidth,
                    this.seam, v)));
            this.rows[k + V_EDGE] = (float) ApparitionMath.smoothstep(0, look.edgeTop, 1 - v);
        }
    }

    /**
     * The density of the mist on a lattice over the image:
     * {@code mix(floor, 1, fog) * mix(1, breakup, low * amount)}. Both
     * patterns are sums of sines of a clock angle plus terms linear in u and
     * v, so each node costs a few multiplications.
     */
    private void fillDensity() {
        double shift = this.phase * ApparitionLook.FOG_PHASE;
        fillPattern(1, 0, shift, 0, ApparitionLook.FOG_STRETCH, shift);
        for (int i = 0; i < this.density.length; i++) {
            this.density[i] = (float) ColorMath.mix(ApparitionLook.FOG_FLOOR, 1, this.pattern[i]);
        }
        // The break-up reads the image turned: its x runs up the image, its y across.
        fillPattern(0, ApparitionLook.BREAKUP_SCALE, ApparitionLook.BREAKUP_OFFSET,
                ApparitionLook.BREAKUP_SCALE, 0, ApparitionLook.BREAKUP_OFFSET);
        for (int row = 0; row <= FOG_ROWS; row++) {
            double low = Math.pow(1 - row / (double) FOG_ROWS, ApparitionLook.LOW_POWER) * ApparitionLook.BREAKUP;
            for (int column = 0; column <= FOG_COLUMNS; column++) {
                int i = row * FOG_STRIDE + column;
                double breakup = ApparitionMath.smoothstep(ApparitionLook.BREAKUP_FROM, ApparitionLook.BREAKUP_TO,
                        this.pattern[i]);
                this.density[i] *= (float) ColorMath.mix(1, breakup, low);
            }
        }
    }

    /** The wobble of the dissolve seam on the same lattice. */
    private void fillWobble(ApparitionLook look) {
        fillPattern(look.wobbleScale, 0, this.phase, 0, look.wobbleScale, this.phase);
        for (int i = 0; i < this.wobble.length; i++) {
            this.wobble[i] = (float) (look.wobble * (this.pattern[i] - HALF));
        }
    }

    /**
     * Evaluates the slow mist {@code drift(p, clock)} of the shader on the
     * lattice, for {@code p.x = xu * u + xv * v + x0} and
     * {@code p.y = yu * u + yv * v + y0}. Row 0 of the lattice is v = 0.
     */
    private void fillPattern(double xu, double xv, double x0, double yu, double yv, double y0) {
        for (int wave = 0; wave < WAVES; wave++) {
            double[] w = ApparitionLook.DRIFT[wave];
            double across = w[1] * xu + w[2] * yu;
            double up = w[1] * xv + w[2] * yv;
            double constant = w[1] * x0 + w[2] * y0 + w[3] * this.clock + w[4];
            for (int column = 0; column <= FOG_COLUMNS; column++) {
                double angle = across * column / FOG_COLUMNS + constant;
                this.sinAcross[wave * FOG_STRIDE + column] = w[0] * ApparitionMath.sin(angle);
                this.cosAcross[wave * FOG_STRIDE + column] = w[0] * ApparitionMath.cos(angle);
            }
            for (int row = 0; row <= FOG_ROWS; row++) {
                double angle = up * row / FOG_ROWS;
                this.sinUp[wave * (FOG_ROWS + 1) + row] = ApparitionMath.sin(angle);
                this.cosUp[wave * (FOG_ROWS + 1) + row] = ApparitionMath.cos(angle);
            }
        }
        for (int row = 0; row <= FOG_ROWS; row++) {
            for (int column = 0; column <= FOG_COLUMNS; column++) {
                double sum = 0;
                for (int wave = 0; wave < WAVES; wave++) {
                    // sin(a + b) = sin a cos b + cos a sin b
                    sum += this.sinAcross[wave * FOG_STRIDE + column] * this.cosUp[wave * (FOG_ROWS + 1) + row]
                            + this.cosAcross[wave * FOG_STRIDE + column] * this.sinUp[wave * (FOG_ROWS + 1) + row];
                }
                this.pattern[row * FOG_STRIDE + column] = HALF + HALF * sum;
            }
        }
    }

    /**
     * Looks a lattice up at a point of the image.
     *
     * @param lattice {@link #density} or {@link #wobble}
     * @param u across the image
     * @param v up the image
     * @return the interpolated value
     */
    static double lattice(float[] lattice, double u, double v) {
        double x = u <= 0 ? 0 : u >= 1 ? FOG_COLUMNS : u * FOG_COLUMNS;
        double y = v <= 0 ? 0 : v >= 1 ? FOG_ROWS : v * FOG_ROWS;
        int column = Math.min(FOG_COLUMNS - 1, (int) x);
        int row = Math.min(FOG_ROWS - 1, (int) y);
        double fx = x - column;
        double fy = y - row;
        int i = row * FOG_STRIDE + column;
        double below = lattice[i] + (lattice[i + 1] - lattice[i]) * fx;
        double above = lattice[i + FOG_STRIDE] + (lattice[i + FOG_STRIDE + 1] - lattice[i + FOG_STRIDE]) * fx;
        return below + (above - below) * fy;
    }
}
