package view.stage;

/**
 * The shaft of scattered light between a card and its image: the beam
 * shader of {@code src/mirage.js} on a quad that stands on the card, under
 * the image, and always turns to the lens.
 *
 * <p>The beam is smooth, so one sample per frame pixel is taken (the mean of
 * the runtime's four render pixels differs from it by a fraction of a
 * percent). One beam is prepared at a time; its rows may then be drawn by
 * several threads.
 */
final class ApparitionBeam {
    /** The beam widens from its throat to full width with the height to this power. */
    private static final double SPREAD_POWER = 0.8;
    /** Width of the bright core relative to the half width of the beam. */
    private static final double CORE = 0.62;
    /** Sharpness of the falloff to the sides. */
    private static final double FALLOFF = 2.4;
    /** The beam fades out toward the sides of its quad between these distances from the middle. */
    private static final double SIDE_FROM = 0.40;
    private static final double SIDE_TO = 0.5;
    /** The beam comes in over this first part of its height. */
    private static final double FOOT = 0.05;
    /** It thins upward as (1 - v) to this power. */
    private static final double THIN_POWER = 3.4;
    /** Streaks: base, depth, number across the quad at full width, floor of the width they scale with. */
    private static final double STREAK_BASE = 0.74;
    private static final double STREAK_DEPTH = 0.26;
    private static final double STREAKS = 95.0;
    private static final double STREAK_FLOOR = 0.25;
    /** The streaks sway: waves up the beam, and how far. */
    private static final double SWAY_WAVES = 7.0;
    private static final double SWAY = 1.1;
    /** Light of the beam at full strength. */
    private static final double LIGHT_GAIN = 0.040;
    /** Fragments fainter than this are not drawn. */
    private static final double DISCARD = 0.0004;
    /** Veil of the beam relative to its light. */
    private static final double VEIL = 0.12;

    private static final int ROWS = 256;
    private static final int ROW_HALF_WIDTH = 0;
    private static final int ROW_LIGHT = 1;
    private static final int ROW_SWAY = 2;
    private static final int ROW_STRIDE = 3;
    private static final int FALL_STEPS = 1024;
    private static final double FALL_RANGE = 6.0;
    private static final float[] FALL = buildFall();
    private static final double HALF = 0.5;
    private static final int LIGHT = ApparitionFrame.LIGHT_CHANNELS;
    private static final int CORNERS = 4;

    private final Camera camera;
    private final ApparitionLook look;
    private final StagePack pack;
    private final int frameWidth;
    private final float[] rows = new float[(ROWS + 2) * ROW_STRIDE];
    private final double[] point = new double[2];

    // The quad of the beam in hand: origin (bottom centre), axis across, normal, size.
    private double originX;
    private double originY;
    private double originZ;
    private double acrossX;
    private double acrossZ;
    private double normalX;
    private double normalZ;
    private double quadWidth;
    private double quadHeight;
    private double clipY;
    private double planeOffset;
    private int x0;
    private int y0;
    private int x1;
    private int y1;

    ApparitionBeam(StagePack pack, ApparitionLook look) {
        this.pack = pack;
        this.camera = pack.camera();
        this.look = look;
        this.frameWidth = pack.width();
    }

    private static float[] buildFall() {
        float[] table = new float[FALL_STEPS + 2];
        for (int i = 0; i <= FALL_STEPS + 1; i++) {
            table[i] = i >= FALL_STEPS ? 0f : (float) Math.exp(-FALLOFF * i * FALL_RANGE / FALL_STEPS);
        }
        return table;
    }

    /**
     * Sets the beam of an apparition up for drawing.
     *
     * @param pose the apparition in this frame
     * @return false if the beam shows nothing
     */
    boolean prepare(ApparitionPose pose) {
        double strength = pose.strength;
        if (strength * LIGHT_GAIN < DISCARD) {
            return false;
        }
        // The quad turns about the vertical axis to face the lens.
        double towardX = this.camera.position(0) - pose.rootX;
        double towardZ = this.camera.position(2) - pose.rootZ;
        double length = Math.hypot(towardX, towardZ);
        this.normalX = towardX / length;
        this.normalZ = towardZ / length;
        this.acrossX = this.normalZ;
        this.acrossZ = -this.normalX;
        double[] offset = this.look.beamOffset;
        this.originX = pose.rootX + pose.scale * (this.acrossX * offset[0] + this.normalX * offset[2]);
        this.originY = pose.rootY + pose.sink + pose.scale * offset[1];
        this.originZ = pose.rootZ + pose.scale * (this.acrossZ * offset[0] + this.normalZ * offset[2]);
        this.quadWidth = pose.width * this.look.beamWidth * pose.scale;
        this.quadHeight = pose.height * this.look.beamHeight * pose.scale;
        this.planeOffset = (this.originX - this.camera.position(0)) * this.normalX
                + (this.originZ - this.camera.position(2)) * this.normalZ;
        // What lies under the top of the card is hidden by the card and the cloth.
        this.clipY = this.pack.slot(pose.slot).position()[1] + this.look.cardThickness * HALF;

        // Above this height the beam is fainter than the runtime draws.
        double top = Math.min(1, 1 - Math.pow(DISCARD / (strength * LIGHT_GAIN), 1 / THIN_POWER));
        double throat = this.look.cardWidth * HALF / (pose.width * this.look.beamWidth);
        for (int i = 0; i <= ROWS + 1; i++) {
            double v = Math.min(1.0, i / (double) ROWS);
            int k = i * ROW_STRIDE;
            this.rows[k + ROW_HALF_WIDTH] = (float) (throat + (HALF - throat) * Math.pow(v, SPREAD_POWER));
            this.rows[k + ROW_LIGHT] = (float) (ApparitionMath.smoothstep(0, FOOT, v) * Math.pow(1 - v, THIN_POWER)
                    * strength * LIGHT_GAIN);
            this.rows[k + ROW_SWAY] = (float) (ApparitionMath.sin(v * SWAY_WAVES - pose.clock) * SWAY);
        }

        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int corner = 0; corner < CORNERS; corner++) {
            double across = ((corner & 1) == 0 ? -HALF : HALF) * this.quadWidth;
            double up = (corner & 2) == 0 ? 0 : top * this.quadHeight;
            this.camera.project(this.originX + this.acrossX * across, this.originY + up,
                    this.originZ + this.acrossZ * across, this.point);
            minX = Math.min(minX, this.point[0]);
            maxX = Math.max(maxX, this.point[0]);
            minY = Math.min(minY, this.point[1]);
            maxY = Math.max(maxY, this.point[1]);
        }
        this.x0 = Math.max(0, (int) Math.floor(minX));
        this.y0 = Math.max(0, (int) Math.floor(minY));
        this.x1 = Math.min(this.camera.width(), (int) Math.ceil(maxX));
        this.y1 = Math.min(this.camera.height(), (int) Math.ceil(maxY));
        return this.x1 > this.x0 && this.y1 > this.y0;
    }

    /**
     * Left column of the beam's rectangle.
     *
     * @return frame x
     */
    int x() {
        return this.x0;
    }

    /**
     * Top row of the beam's rectangle.
     *
     * @return frame y
     */
    int y() {
        return this.y0;
    }

    /**
     * Width of the beam's rectangle.
     *
     * @return pixels
     */
    int columns() {
        return this.x1 - this.x0;
    }

    /**
     * Height of the beam's rectangle.
     *
     * @return pixels
     */
    int rows() {
        return this.y1 - this.y0;
    }

    /**
     * Lays rows of the prepared beam over the layer.
     *
     * @param layer the light layer of the frame
     * @param fromRow first frame row
     * @param toRow frame row after the last
     */
    void draw(float[] layer, int fromRow, int toRow) {
        double[] basis = this.camera.rayBasis();
        double eyeX = this.camera.position(0);
        double eyeY = this.camera.position(1);
        double eyeZ = this.camera.position(2);
        double tintRed = this.look.tint[0];
        double tintGreen = this.look.tint[1];
        double tintBlue = this.look.tint[2];
        double invWidth = 1 / this.quadWidth;
        double invHeight = 1 / this.quadHeight;
        for (int y = fromRow; y < toRow; y++) {
            double py = y + HALF;
            for (int x = this.x0; x < this.x1; x++) {
                double px = x + HALF;
                double dx = basis[0] + px * basis[3] + py * basis[6];
                double dy = basis[1] + px * basis[4] + py * basis[7];
                double dz = basis[2] + px * basis[5] + py * basis[8];
                double t = this.planeOffset / (dx * this.normalX + dz * this.normalZ);
                double worldY = eyeY + t * dy;
                double v = (worldY - this.originY) * invHeight;
                if (v <= 0 || v >= 1 || worldY < this.clipY) {
                    continue;
                }
                double u = ((eyeX + t * dx - this.originX) * this.acrossX
                        + (eyeZ + t * dz - this.originZ) * this.acrossZ) * invWidth + HALF;
                double side = Math.abs(u - HALF);
                if (side >= SIDE_TO) {
                    continue;
                }
                double row = v * ROWS;
                int i = (int) row;
                double f = row - i;
                int k = i * ROW_STRIDE;
                double halfWidth = this.rows[k + ROW_HALF_WIDTH]
                        + (this.rows[k + ROW_STRIDE + ROW_HALF_WIDTH] - this.rows[k + ROW_HALF_WIDTH]) * f;
                double core = side / (halfWidth * CORE);
                double fall = core * core * (FALL_STEPS / FALL_RANGE);
                if (fall >= FALL_STEPS) {
                    continue;
                }
                int q = (int) fall;
                double lateral = (FALL[q] + (FALL[q + 1] - FALL[q]) * (fall - q))
                        * (1 - ApparitionMath.smoothstep(SIDE_FROM, SIDE_TO, side));
                double vertical = this.rows[k + ROW_LIGHT]
                        + (this.rows[k + ROW_STRIDE + ROW_LIGHT] - this.rows[k + ROW_LIGHT]) * f;
                double amount = lateral * vertical;
                // The streaks only ever take light away: skip what is too faint before working them out.
                if (amount < DISCARD) {
                    continue;
                }
                double sway = this.rows[k + ROW_SWAY]
                        + (this.rows[k + ROW_STRIDE + ROW_SWAY] - this.rows[k + ROW_SWAY]) * f;
                amount *= STREAK_BASE + STREAK_DEPTH * ApparitionMath.sin((u - HALF) * STREAKS
                        / Math.max(STREAK_FLOOR, halfWidth * 2) + sway);
                if (amount < DISCARD) {
                    continue;
                }
                float keep = (float) (1 - amount * VEIL);
                int o = LIGHT * (y * this.frameWidth + x);
                layer[o] = (float) (tintRed * amount) + layer[o] * keep;
                layer[o + 1] = (float) (tintGreen * amount) + layer[o + 1] * keep;
                layer[o + 2] = (float) (tintBlue * amount) + layer[o + 2] * keep;
                layer[o + 3] = (float) (amount * VEIL) + layer[o + 3] * keep;
            }
        }
    }
}
