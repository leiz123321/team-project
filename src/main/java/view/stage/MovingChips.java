package view.stage;

import java.util.Arrays;

/**
 * One column of a group of chips sliding from one spot to another, in one
 * frame.
 *
 * <p>The column is the column sprite of the spot it left dissolving into the
 * sprite of the spot it nears, moved and scaled with the perspective (its
 * axis, the far rim of its top and the near rim of its base are followed
 * through the camera) and brightened or dimmed with the pool of the key
 * lamp. The light the standing apparitions spill on the column at either
 * spot travels and dissolves with the sprite it belongs to. At the two ends
 * of the slide that is exactly the settled sprite with its spill light. The
 * path between two spots is bowed where a straight line would take the chips
 * across a card slot.
 *
 * <p>{@link #prepare} works out the samples of the exposure on the rendering
 * thread; the bands of rows are then drawn by the thread pool.
 */
final class MovingChips implements RenderPool.Bands {
    /** The bow of a chip path is tried in steps of this many metres to either side. */
    private static final double BOW_STEP = 0.02;
    private static final int BOW_STEPS = 10;
    private static final int BOW_PROBES = 96;
    /** Shapes of the bow that are tried: symmetric, widest early, widest late. */
    private static final double[] BOW_SKEWS = {1, 1.0 / 3, 3};
    /** Room left between a sliding chip and a card slot, metres. */
    private static final double BOW_CLEARANCE = 0.015;

    private static final double CHIP_ATTACK = 1.15;
    private static final double CHIP_SETTLE = 3.0;
    /**
     * Sliding chips are at rest from this fraction of the slide's duration on: the last exposure
     * of the slide then sees them standing still, exactly where the settled sprites are.
     */
    private static final double CHIP_REST_START = 0.94;

    /** Values of an anchor: where a standing column appears in the frame. */
    private static final int ANCHOR = 4;
    private static final int CENTRE = 0;
    private static final int TOP = 1;
    private static final int BOTTOM = 2;
    private static final int SCALE = 3;
    private static final int BOX = 4;

    private final StagePack pack;
    private final MotionBlur blur;
    private final Camera camera;
    private final Lamp lamp;
    private final int width;
    private final int height;
    private final float[] linear;
    private final float[] unit;
    private final double chipRadius;
    private final double chipHeight;
    private final double cardWidth;
    private final double cardHeight;
    private final double[][] chipBow;
    private final double[][] chipSkew;
    private final double[] point = new double[2];

    private int x0;
    private int y0;
    private int x1;
    private int y1;
    private int samples;
    private Sprite from;
    private Sprite to;

    // The light the standing apparitions spill on the two source sprites, and what the sprites and it cover.
    private final LightLayer[] fromLights;
    private final float[] fromLightStrength;
    private int fromLightCount;
    private final LightLayer[] toLights;
    private final float[] toLightStrength;
    private int toLightCount;
    private final int[] fromBox = new int[BOX];
    private final int[] toBox = new int[BOX];

    // Per sample and per source sprite: destination pixel -> source pixel, and the weight of the source.
    private final double[] fromX = new double[MotionBlur.MAX_SAMPLES * 2];
    private final double[] fromY = new double[MotionBlur.MAX_SAMPLES * 2];
    private final double[] toX = new double[MotionBlur.MAX_SAMPLES * 2];
    private final double[] toY = new double[MotionBlur.MAX_SAMPLES * 2];
    private final float[] fromWeight = new float[MotionBlur.MAX_SAMPLES];
    private final float[] toWeight = new float[MotionBlur.MAX_SAMPLES];
    private final float[] fromGain = new float[MotionBlur.MAX_SAMPLES];
    private final float[] toGain = new float[MotionBlur.MAX_SAMPLES];
    private final float[] travelX = new float[MotionBlur.MAX_SAMPLES];
    private final float[] travelY = new float[MotionBlur.MAX_SAMPLES];
    private final int[] taps = new int[MotionBlur.MAX_SAMPLES];
    private final int[] box = new int[MotionBlur.MAX_SAMPLES * BOX];

    private final double[] anchorFrom = new double[ANCHOR];
    private final double[] anchorTo = new double[ANCHOR];
    private final double[] anchorNow = new double[ANCHOR];
    private final double[] world = new double[2];

    MovingChips(StagePack pack, MotionBlur blur) {
        this.pack = pack;
        this.blur = blur;
        this.camera = pack.camera();
        this.lamp = new Lamp(pack.manifest());
        this.width = pack.width();
        this.height = pack.height();
        this.linear = pack.linear8();
        this.unit = ColorMath.unitTable8();
        this.chipRadius = pack.manifest().number("chip.radius");
        this.chipHeight = pack.manifest().number("chip.height");
        this.cardWidth = pack.manifest().number("card.width");
        this.cardHeight = pack.manifest().number("card.height");
        this.chipBow = new double[pack.spotCount()][pack.spotCount()];
        this.chipSkew = new double[pack.spotCount()][pack.spotCount()];
        this.fromLights = new LightLayer[pack.slotCount()];
        this.fromLightStrength = new float[pack.slotCount()];
        this.toLights = new LightLayer[pack.slotCount()];
        this.toLightStrength = new float[pack.slotCount()];
        findChipPaths();
    }

    /**
     * How far from the camera a column of a sliding group is at the frame time, for drawing moving things far to near.
     *
     * @param state the table state
     * @param move the handle of the move
     * @param column the column index
     * @return the world z of the column
     */
    double depth(FrameState state, int move, int column) {
        double progress = MotionBlur.progress(state.clock(), state.moveStart(move), state.moveDuration(move));
        return chipPosition(this.pack.spot(state.moveFrom(move)), this.pack.spot(state.moveTo(move)), column,
                chipEase(progress), this.point);
    }

    /**
     * The number of bands the prepared column is drawn in.
     *
     * @return the band count
     */
    int bands() {
        return MotionBlur.bands(this.y0, this.y1);
    }

    /** Drops the references to sprites so that a finished frame does not keep them alive. */
    void release() {
        this.from = null;
        this.to = null;
        Arrays.fill(this.fromLights, null);
        Arrays.fill(this.toLights, null);
        this.fromLightCount = 0;
        this.toLightCount = 0;
    }

    /**
     * Marks the rectangle the prepared column is drawn into.
     *
     * @param touched receives the rectangle
     */
    void mark(TileMask touched) {
        touched.mark(this.x0, this.y0, this.x1 - this.x0, this.y1 - this.y0);
    }

    /**
     * Where a column of a sliding group stands when the group has travelled
     * a fraction of its way: on the straight line between the two spots,
     * bowed sideways so that the chips pass beside the card slots. The bow
     * may be skewed: it then reaches its widest point early or late.
     *
     * @return the depth (world z) of the column
     */
    private double chipPosition(SpotInfo from, SpotInfo to, int column, double eased, double[] out) {
        double dx = to.columnX(column) - from.columnX(column);
        double dz = to.columnZ(column) - from.columnZ(column);
        double length = Math.hypot(dx, dz);
        double skew = this.chipSkew[from.index()][to.index()];
        double along = eased / (eased + (1 - eased) * skew);
        double bow = this.chipBow[from.index()][to.index()] * Math.sin(Math.PI * along);
        out[0] = ColorMath.mix(from.columnX(column), to.columnX(column), eased) - dz / length * bow;
        out[1] = ColorMath.mix(from.columnZ(column), to.columnZ(column), eased) + dx / length * bow;
        return out[1];
    }

    /**
     * Finds, for every pair of spots, the gentlest sideways bow of the path
     * between them with which no chip of a sliding group touches a card slot.
     */
    private void findChipPaths() {
        int spots = this.pack.spotCount();
        double[] position = new double[2];
        for (int from = 0; from < spots; from++) {
            for (int to = 0; to < spots; to++) {
                this.chipSkew[from][to] = 1;
                if (from == to) {
                    continue;
                }
                int fewest = Integer.MAX_VALUE;
                double bestBow = 0;
                double bestSkew = 1;
                // Bows of 0, +1, -1, +2, -2, ... steps, each symmetric first: the first free one is the gentlest.
                for (int step = 0; step <= 2 * BOW_STEPS && fewest > 0; step++) {
                    for (double skew : BOW_SKEWS) {
                        this.chipBow[from][to] = (step % 2 == 1 ? 1 : -1) * ((step + 1) / 2) * BOW_STEP;
                        this.chipSkew[from][to] = skew;
                        int hits = 0;
                        for (int column = 0; column < this.pack.columnCount(); column++) {
                            for (int i = 1; i < BOW_PROBES; i++) {
                                chipPosition(this.pack.spot(from), this.pack.spot(to), column,
                                        i / (double) BOW_PROBES, position);
                                hits += overCard(position[0], position[1]) ? 1 : 0;
                            }
                        }
                        if (hits < fewest) {
                            fewest = hits;
                            bestBow = this.chipBow[from][to];
                            bestSkew = skew;
                        }
                    }
                }
                this.chipBow[from][to] = bestBow;
                this.chipSkew[from][to] = bestSkew;
            }
        }
    }

    /** Whether a chip standing at a point of the felt would touch a card lying in any slot. */
    private boolean overCard(double x, double z) {
        double reach = this.chipRadius + BOW_CLEARANCE;
        for (int slot = 0; slot < this.pack.slotCount(); slot++) {
            double[] centre = this.pack.slot(slot).centre();
            if (Math.abs(x - centre[0]) < this.cardWidth / 2 + reach
                    && Math.abs(z - centre[2]) < this.cardHeight / 2 + reach) {
                return true;
            }
        }
        return false;
    }

    /** How far sliding chips have travelled at a fraction of the slide's duration. */
    private static double chipEase(double progress) {
        return Easing.settle(progress / CHIP_REST_START, CHIP_ATTACK, CHIP_SETTLE);
    }

    /**
     * Works out the samples of a sliding column.
     *
     * @param state the table state
     * @param move the handle of the move
     * @param column the column index
     * @param spill the lamps of the standing apparitions: strength and kind per slot
     * @return false if there is nothing to draw
     */
    boolean prepare(FrameState state, int move, int column, SpillLamps spill) {
        int count = state.moveColumn(move, column);
        SpotInfo origin = this.pack.spot(state.moveFrom(move));
        SpotInfo goal = this.pack.spot(state.moveTo(move));
        this.from = this.pack.chip(origin.index(), column, count);
        this.to = this.pack.chip(goal.index(), column, count);
        this.fromLightCount = collectLights(origin.index(), column, count, spill, this.fromLights,
                this.fromLightStrength);
        this.toLightCount = collectLights(goal.index(), column, count, spill, this.toLights, this.toLightStrength);
        sourceBox(this.from, this.fromLights, this.fromLightCount, this.fromBox);
        sourceBox(this.to, this.toLights, this.toLightCount, this.toBox);
        anchor(origin.columnX(column), origin.columnZ(column), count, this.anchorFrom);
        anchor(goal.columnX(column), goal.columnZ(column), count, this.anchorTo);
        double fromLight = this.lamp.irradianceUp(origin.columnX(column), 0, origin.columnZ(column));
        double toLight = this.lamp.irradianceUp(goal.columnX(column), 0, goal.columnZ(column));
        double[] world = this.world;

        double time = state.clock();
        double start = state.moveStart(move);
        double duration = state.moveDuration(move);
        double easedNow = chipEase(MotionBlur.progress(time, start, duration));
        double easedBefore = chipEase(MotionBlur.progress(time - MotionBlur.SHUTTER_SECONDS, start, duration));
        chipPosition(origin, goal, column, easedNow, world);
        anchor(world[0], world[1], count, this.anchorNow);
        double centreNow = this.anchorNow[CENTRE];
        double bottomNow = this.anchorNow[BOTTOM];
        chipPosition(origin, goal, column, easedBefore, world);
        anchor(world[0], world[1], count, this.anchorNow);
        this.samples = MotionBlur.sampleCount(Math.hypot(centreNow - this.anchorNow[CENTRE],
                bottomNow - this.anchorNow[BOTTOM]));

        this.x0 = this.width;
        this.y0 = this.height;
        this.x1 = 0;
        this.y1 = 0;
        boolean any = false;
        double slice = MotionBlur.SHUTTER_SECONDS / this.samples;
        for (int i = 0; i < this.samples; i++) {
            double at = time - slice * (i + 0.5);
            double p = MotionBlur.progress(at, start, duration);
            double eased = chipEase(p);
            chipPosition(origin, goal, column, eased, world);
            anchor(world[0], world[1], count, this.anchorNow);
            double light = this.lamp.irradianceUp(world[0], 0, world[1]);
            double weight = state.moveWeightAt(move, p) / this.samples;
            // The column is the sprite of the spot it left, dissolving into the sprite of the spot it nears.
            this.fromWeight[i] = (float) (weight * (1 - eased));
            this.toWeight[i] = (float) (weight * eased);
            this.fromGain[i] = (float) (light / fromLight);
            this.toGain[i] = (float) (light / toLight);
            mapping(i, this.anchorFrom, this.fromX, this.fromY);
            mapping(i, this.anchorTo, this.toX, this.toY);
            // How far the column travels during this sample's slice of the exposure, from its start to its end.
            chipPosition(origin, goal, column, chipEase(MotionBlur.progress(at + slice / 2, start, duration)), world);
            anchor(world[0], world[1], count, this.anchorNow);
            double centre = this.anchorNow[CENTRE];
            double bottom = this.anchorNow[BOTTOM];
            chipPosition(origin, goal, column, chipEase(MotionBlur.progress(at - slice / 2, start, duration)), world);
            anchor(world[0], world[1], count, this.anchorNow);
            this.travelX[i] = (float) (centre - this.anchorNow[CENTRE]);
            this.travelY[i] = (float) (bottom - this.anchorNow[BOTTOM]);
            this.taps[i] = MotionBlur.tapCount(Math.hypot(this.travelX[i], this.travelY[i]), this.samples);
            bounds(i);
            any |= weight > 0;
        }
        this.x0 = Math.max(0, this.x0);
        this.y0 = Math.max(0, this.y0);
        this.x1 = Math.min(this.width, this.x1);
        this.y1 = Math.min(this.height, this.y1);
        return any && this.x1 > this.x0 && this.y1 > this.y0;
    }

    /** The layers of light the standing apparitions spill on a settled column, with the strength of each. */
    private int collectLights(int spot, int column, int count, SpillLamps spill, LightLayer[] layers,
                              float[] strengths) {
        int found = 0;
        for (int slot = 0; slot < spill.count(); slot++) {
            if (spill.strength(slot) > 0) {
                LightLayer layer = this.pack.chipSpill(spot, column, count, slot, spill.kind(slot));
                if (layer != null) {
                    layers[found] = layer;
                    strengths[found] = (float) spill.strength(slot);
                    found++;
                }
            }
        }
        return found;
    }

    /** The frame rectangle a source sprite and the light spilled on it cover: left, top, right, bottom. */
    private static void sourceBox(Sprite sprite, LightLayer[] lights, int count, int[] box) {
        box[0] = sprite.x();
        box[1] = sprite.y();
        box[2] = sprite.x() + sprite.width();
        box[3] = sprite.y() + sprite.height();
        for (int k = 0; k < count; k++) {
            box[0] = Math.min(box[0], lights[k].x());
            box[1] = Math.min(box[1], lights[k].y());
            box[2] = Math.max(box[2], lights[k].x() + lights[k].width());
            box[3] = Math.max(box[3], lights[k].y() + lights[k].height());
        }
    }

    /**
     * Where a column of chips standing at a point of the felt appears:
     * the pixel x of its axis, the pixel y of the far rim of its top and
     * of the near rim of its base, and its scale (one over the depth).
     */
    private void anchor(double worldX, double worldZ, int count, double[] anchor) {
        double[] point = this.point;
        double radius = this.chipRadius;
        double depth = this.camera.project(worldX, 0, worldZ, point);
        anchor[CENTRE] = point[0];
        anchor[SCALE] = 1 / depth;
        this.camera.project(worldX, count * this.chipHeight, worldZ - radius, point);
        anchor[TOP] = point[1];
        this.camera.project(worldX, 0, worldZ + radius, point);
        anchor[BOTTOM] = point[1];
    }

    /** The map from destination pixels to the pixels of a source sprite: source = offset + scale * destination. */
    private void mapping(int i, double[] source, double[] mapX, double[] mapY) {
        double[] now = this.anchorNow;
        double scaleX = source[SCALE] / now[SCALE];
        double scaleY = (source[BOTTOM] - source[TOP]) / (now[BOTTOM] - now[TOP]);
        mapX[2 * i] = scaleX;
        mapX[2 * i + 1] = source[CENTRE] - scaleX * now[CENTRE];
        mapY[2 * i] = scaleY;
        mapY[2 * i + 1] = source[TOP] - scaleY * now[TOP];
    }

    /** The destination rectangle that the two source sprites and their spill light cover in a sample. */
    private void bounds(int i) {
        double left = Math.min(destination(this.fromBox[0], this.fromX, i), destination(this.toBox[0], this.toX, i));
        double right = Math.max(destination(this.fromBox[2], this.fromX, i), destination(this.toBox[2], this.toX, i));
        double top = Math.min(destination(this.fromBox[1], this.fromY, i), destination(this.toBox[1], this.toY, i));
        double bottom = Math.max(destination(this.fromBox[3], this.fromY, i),
                destination(this.toBox[3], this.toY, i));
        int padX = 1 + (int) Math.ceil(Math.abs(this.travelX[i]) / 2);
        int padY = 1 + (int) Math.ceil(Math.abs(this.travelY[i]) / 2);
        int b = BOX * i;
        this.box[b] = (int) Math.floor(left) - padX;
        this.box[b + 1] = (int) Math.floor(top) - padY;
        this.box[b + 2] = (int) Math.ceil(right) + padX;
        this.box[b + 3] = (int) Math.ceil(bottom) + padY;
        this.x0 = Math.min(this.x0, this.box[b]);
        this.y0 = Math.min(this.y0, this.box[b + 1]);
        this.x1 = Math.max(this.x1, this.box[b + 2]);
        this.y1 = Math.max(this.y1, this.box[b + 3]);
    }

    private double destination(double source, double[] map, int i) {
        return (source - map[2 * i + 1]) / map[2 * i];
    }

    @Override
    public void run(int band) {
        float[] acc = this.blur.row();
        float[] colour = this.blur.colour();
        int rowFrom = this.y0 + band * MotionBlur.BAND_ROWS;
        int rowTo = Math.min(this.y1, rowFrom + MotionBlur.BAND_ROWS);
        int values = MotionBlur.RGBA * (this.x1 - this.x0);
        for (int y = rowFrom; y < rowTo; y++) {
            Arrays.fill(acc, 0, values, 0f);
            for (int i = 0; i < this.samples; i++) {
                int b = BOX * i;
                if (y < this.box[b + 1] || y >= this.box[b + 3]) {
                    continue;
                }
                int left = Math.max(this.x0, this.box[b]);
                int right = Math.min(this.x1, this.box[b + 2]);
                int taps = this.taps[i];
                float fromShare = this.fromWeight[i] / taps;
                float toShare = this.toWeight[i] / taps;
                for (int x = left; x < right; x++) {
                    // Each pixel looks at the column at a few moments of the slice, about a pixel apart and
                    // shifted by its own dither, so that the column smears along its way. A still column is
                    // not disturbed.
                    float moment = MotionBlur.dither(x, y, i);
                    int a = MotionBlur.RGBA * (x - this.x0);
                    for (int tap = 0; tap < taps; tap++) {
                        double at = MotionBlur.tapMoment(tap, taps, moment);
                        double px = x + MotionBlur.HALF + at * this.travelX[i];
                        double py = y + MotionBlur.HALF + at * this.travelY[i];
                        if (fromShare > 0f) {
                            double sourceX = this.fromX[2 * i] * px + this.fromX[2 * i + 1];
                            double sourceY = this.fromY[2 * i] * py + this.fromY[2 * i + 1];
                            sample(this.from, sourceX, sourceY, colour);
                            accumulate(acc, a, colour, fromShare, this.fromGain[i]);
                            for (int k = 0; k < this.fromLightCount; k++) {
                                addLight(acc, a, this.fromLights[k], sourceX, sourceY,
                                        fromShare * this.fromLightStrength[k]);
                            }
                        }
                        if (toShare > 0f) {
                            double sourceX = this.toX[2 * i] * px + this.toX[2 * i + 1];
                            double sourceY = this.toY[2 * i] * py + this.toY[2 * i + 1];
                            sample(this.to, sourceX, sourceY, colour);
                            accumulate(acc, a, colour, toShare, this.toGain[i]);
                            for (int k = 0; k < this.toLightCount; k++) {
                                addLight(acc, a, this.toLights[k], sourceX, sourceY,
                                        toShare * this.toLightStrength[k]);
                            }
                        }
                    }
                }
            }
            this.blur.composite(acc, y, this.x0, this.x1);
        }
    }

    private void accumulate(float[] acc, int a, float[] colour, float weight, float gain) {
        float lit = weight * gain;
        acc[a] += lit * colour[0];
        acc[a + 1] += lit * colour[1];
        acc[a + 2] += lit * colour[2];
        acc[a + 3] += weight * colour[3];
    }

    /** A bilinear sample of a sprite at a frame position; outside the sprite it is transparent. */
    private void sample(Sprite sprite, double frameX, double frameY, float[] colour) {
        double sx = frameX - 0.5 - sprite.x();
        double sy = frameY - 0.5 - sprite.y();
        int ix = (int) Math.floor(sx);
        int iy = (int) Math.floor(sy);
        float fx = (float) (sx - ix);
        float fy = (float) (sy - iy);
        colour[0] = 0f;
        colour[1] = 0f;
        colour[2] = 0f;
        colour[3] = 0f;
        texel(sprite, ix, iy, (1f - fx) * (1f - fy), colour);
        texel(sprite, ix + 1, iy, fx * (1f - fy), colour);
        texel(sprite, ix, iy + 1, (1f - fx) * fy, colour);
        texel(sprite, ix + 1, iy + 1, fx * fy, colour);
    }

    private void texel(Sprite sprite, int x, int y, float weight, float[] colour) {
        if (weight <= 0f || x < 0 || y < 0 || x >= sprite.width() || y >= sprite.height()) {
            return;
        }
        byte[] samples = sprite.samples();
        int s = Sprite.CHANNELS * (y * sprite.width() + x);
        colour[0] += weight * this.linear[samples[s] & ColorMath.MAX_8];
        colour[1] += weight * this.linear[samples[s + 1] & ColorMath.MAX_8];
        colour[2] += weight * this.linear[samples[s + 2] & ColorMath.MAX_8];
        colour[3] += weight * this.unit[samples[s + 3] & ColorMath.MAX_8];
    }

    /**
     * Adds a bilinear sample of a layer of spill light at a frame position
     * to an accumulated pixel; outside the layer there is no light. The
     * light is that of an apparition's lamp, so the key lamp's gain does not
     * apply to it.
     */
    private void addLight(float[] acc, int a, LightLayer layer, double frameX, double frameY, float weight) {
        double sx = frameX - 0.5 - layer.x();
        double sy = frameY - 0.5 - layer.y();
        int ix = (int) Math.floor(sx);
        int iy = (int) Math.floor(sy);
        if (ix < -1 || iy < -1 || ix >= layer.width() || iy >= layer.height()) {
            return;
        }
        float fx = (float) (sx - ix);
        float fy = (float) (sy - iy);
        lightTexel(acc, a, layer, ix, iy, weight * (1f - fx) * (1f - fy));
        lightTexel(acc, a, layer, ix + 1, iy, weight * fx * (1f - fy));
        lightTexel(acc, a, layer, ix, iy + 1, weight * (1f - fx) * fy);
        lightTexel(acc, a, layer, ix + 1, iy + 1, weight * fx * fy);
    }

    private void lightTexel(float[] acc, int a, LightLayer layer, int x, int y, float weight) {
        if (weight <= 0f || x < 0 || y < 0 || x >= layer.width() || y >= layer.height()) {
            return;
        }
        byte[] samples = layer.samples();
        int s = LightLayer.CHANNELS * (y * layer.width() + x);
        acc[a] += weight * this.linear[samples[s] & ColorMath.MAX_8];
        acc[a + 1] += weight * this.linear[samples[s + 1] & ColorMath.MAX_8];
        acc[a + 2] += weight * this.linear[samples[s + 2] & ColorMath.MAX_8];
    }
}
