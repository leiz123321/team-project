package view.stage;

/**
 * The dust in the light of an apparition: a few dozen soft points that rise
 * through the image over one period of the clock, exactly where the mote
 * shader of {@code src/mirage.js} puts them. A mote behind the body of its
 * own apparition is hidden by it, as the runtime's depth buffer hides it.
 *
 * <p>The runtime draws the motes as points whose size is given in its render
 * pixels (half frame pixels), with 4x multisampling; each point is rasterised
 * here the same way, render pixel by render pixel.
 */
final class ApparitionMotes {
    /** Golden-ratio spacing of the seeds. */
    private static final double SEED_STEP = 0.61803398875;
    /** Smallest size of a mote, metres. */
    private static final double SIZE_BASE = 0.0009;
    /** Spread of the sizes, metres. */
    private static final double SIZE_SPREAD = 0.0008;
    private static final double SIZE_STEP = 0.381966;
    /** Where across the image a mote rises: a hash of its seed. */
    private static final double ACROSS_HASH = 7.31;
    /** The cloud of motes widens from this share of the image width at the bottom ... */
    private static final double WIDTH_BASE = 0.55;
    /** ... by this share toward the top. */
    private static final double WIDTH_GROWTH = 0.45;
    /** Sideways swing of a mote: phase per seed, and reach in metres. */
    private static final double SWING_PHASE = 21.0;
    private static final double SWING = 0.003;
    /** A mote rises from this height to this much more, in image heights. */
    private static final double RISE_BASE = 0.04;
    private static final double RISE = 0.92;
    /** Depth of a mote in front of or behind the image: phase per seed, and reach in metres. */
    private static final double DEPTH_PHASE = 38.0;
    private static final double DEPTH = 0.006;
    /** Light of a mote at mid life, and what a dissolving apparition adds. */
    private static final double ALPHA = 0.05;
    private static final double ALPHA_DISSOLVE = 0.16;
    /** The motes fade over this last part of the dissolve. */
    private static final double FADE_FROM = 0.7;
    private static final double FADE_SPAN = 0.3;
    /** A point is never drawn nearer than this, and its size is kept between these render pixels. */
    private static final double NEAREST = 0.15;
    private static final double SIZE_MIN = 0.6;
    private static final double SIZE_MAX = 3.2;
    /** Fragments fainter than this are not drawn. */
    private static final double DISCARD = 0.001;
    /** Veil of a mote relative to its light. */
    private static final double VEIL = 0.2;
    /** The runtime draws at twice the frame size. */
    private static final int RENDER_SCALE = 2;
    private static final double HALF = 0.5;
    private static final int LIGHT = ApparitionFrame.LIGHT_CHANNELS;

    private final Camera camera;
    private final ApparitionLook look;
    private final double period;
    private final float[] seeds;
    private final float[] sizes;
    private final double[] samplePositions;
    private final double renderHeight;
    private final int frameWidth;
    private final int frameHeight;
    private final double[] point = new double[2];

    ApparitionMotes(StagePack pack, ApparitionLook look, float[] across) {
        this.camera = pack.camera();
        this.look = look;
        this.period = pack.manifest().number("apparition.period");
        this.seeds = new float[look.motes];
        this.sizes = new float[look.motes];
        for (int k = 0; k < look.motes; k++) {
            // The runtime keeps both as 32-bit floats.
            this.seeds[k] = (float) ((k * SEED_STEP) % 1);
            this.sizes[k] = (float) (SIZE_BASE + SIZE_SPREAD * ((k * SIZE_STEP) % 1));
        }
        this.samplePositions = pack.manifest().numbers("faces.filter.msaa");
        this.frameWidth = pack.width();
        this.frameHeight = pack.height();
        this.renderHeight = this.frameHeight * (double) RENDER_SCALE;
    }

    /**
     * Draws the motes of one apparition over the layer.
     *
     * @param pose the apparition in this frame
     * @param tracer a tracer of the calling thread, to find what the body hides
     * @param layer the light layer of the frame
     * @param frame the frame, to report what was written
     */
    void draw(ApparitionPose pose, ApparitionTracer tracer, float[] layer, ApparitionFrame frame) {
        double strength = pose.birth * (1 - ColorMath.smooth((pose.dissolve - FADE_FROM) / FADE_SPAN)) * pose.gain;
        double brightness = strength * (ALPHA + ALPHA_DISSOLVE * pose.dissolve);
        if (brightness < DISCARD) {
            return;
        }
        // The dust hangs on a group that turns to the lens about the vertical axis, raised by the sink of a bust.
        double towardX = this.camera.position(0) - pose.rootX;
        double towardZ = this.camera.position(2) - pose.rootZ;
        double length = Math.hypot(towardX, towardZ);
        double normalX = towardX / length;
        double normalZ = towardZ / length;
        double acrossX = normalZ;
        double acrossZ = -normalX;
        tracer.bind(pose);
        for (int k = 0; k < this.seeds.length; k++) {
            double seed = this.seeds[k];
            double age = ApparitionMath.fract(pose.time / this.period + seed);
            double life = Math.sin(age * Math.PI);
            double alpha = life * life * brightness;
            if (alpha < DISCARD) {
                continue;
            }
            double spread = (WIDTH_BASE + WIDTH_GROWTH * age) * pose.width;
            double x = (ApparitionMath.fract(seed * ACROSS_HASH) - HALF) * spread
                    + Math.sin(pose.clock + seed * SWING_PHASE) * SWING;
            double y = (RISE_BASE + age * RISE) * pose.height;
            double z = Math.sin(seed * DEPTH_PHASE) * DEPTH;
            double depth = this.camera.project(pose.rootX + pose.scale * (acrossX * x + normalX * z),
                    pose.rootY + pose.sink + pose.scale * y,
                    pose.rootZ + pose.scale * (acrossZ * x + normalZ * z), this.point);
            // Hidden where the body's skin lies in front of the mote.
            tracer.prime(this.point[0], this.point[1]);
            tracer.trace(this.point[0], this.point[1]);
            if (tracer.hides(depth)) {
                continue;
            }
            double size = Math.max(SIZE_MIN, Math.min(SIZE_MAX,
                    this.sizes[k] * this.renderHeight / Math.max(NEAREST, depth)));
            point(layer, frame, this.point[0] * RENDER_SCALE, this.point[1] * RENDER_SCALE, size, alpha);
        }
    }

    /**
     * Rasterises one point as the runtime does: a square of the point size
     * in render pixels; each render pixel is shaded once at its centre and
     * counts with the share of its multisample positions the square covers.
     */
    private void point(float[] layer, ApparitionFrame frame, double centreX, double centreY, double size,
                       double alpha) {
        double reach = size * HALF;
        int left = (int) Math.floor(centreX - reach);
        int right = (int) Math.floor(centreX + reach);
        int top = (int) Math.floor(centreY - reach);
        int bottom = (int) Math.floor(centreY + reach);
        double share = 2.0 / this.samplePositions.length;
        double pixelShare = 1.0 / (RENDER_SCALE * RENDER_SCALE);
        for (int j = top; j <= bottom; j++) {
            for (int i = left; i <= right; i++) {
                int frameX = i / RENDER_SCALE;
                int frameY = j / RENDER_SCALE;
                if (i < 0 || j < 0 || frameX >= this.frameWidth || frameY >= this.frameHeight) {
                    continue;
                }
                double covered = 0;
                for (int s = 0; s < this.samplePositions.length; s += 2) {
                    double sx = i + HALF + this.samplePositions[s] - centreX;
                    double sy = j + HALF + this.samplePositions[s + 1] - centreY;
                    if (Math.abs(sx) <= reach && Math.abs(sy) <= reach) {
                        covered += share;
                    }
                }
                if (covered <= 0) {
                    continue;
                }
                double radius = Math.hypot(i + HALF - centreX, j + HALF - centreY) / size;
                double amount = (1 - ApparitionMath.smoothstep(0, HALF, radius)) * alpha;
                if (amount < DISCARD) {
                    continue;
                }
                amount *= covered * pixelShare;
                float keep = (float) (1 - amount * VEIL);
                int o = LIGHT * (frameY * this.frameWidth + frameX);
                layer[o] = (float) (this.look.tint[0] * amount) + layer[o] * keep;
                layer[o + 1] = (float) (this.look.tint[1] * amount) + layer[o + 1] * keep;
                layer[o + 2] = (float) (this.look.tint[2] * amount) + layer[o + 2] * keep;
                layer[o + 3] = (float) (amount * VEIL) + layer[o + 3] * keep;
                frame.touch(frameX, frameY, 1, 1);
            }
        }
    }
}
