package view.stage;

import java.util.Arrays;

/**
 * The compositor: turns a {@link FrameState} into a finished frame.
 *
 * <p>Per frame, in linear light at the frame size:
 * <ol>
 * <li>the physical layer is brought up to date in the rectangles where the
 *     table changed (cards, chips, button, the flickering spill light);</li>
 * <li>things in motion are drawn over it, motion-blurred;</li>
 * <li>the {@link ApparitionRenderer} writes its light and veil;</li>
 * <li>the display transform runs where the linear frame changed;</li>
 * <li>film grain is laid over the whole frame while it is packed to 8 bits.</li>
 * </ol>
 * A frame is a pure function of the state it is given: rendering the same
 * state twice, with any number of threads, gives the same pixels.
 *
 * <p>A renderer is used by one thread at a time (its own thread pool does the
 * splitting); it keeps the previous frame to know what changed.
 */
public final class StageRenderer implements AutoCloseable {
    /** Index into {@link #timings()}: turning the state into drawing steps and finding what changed. */
    public static final int TIME_PREPARE = 0;
    /** Index into {@link #timings()}: composing the physical layer where it changed. */
    public static final int TIME_PHYSICAL = 1;
    /** Index into {@link #timings()}: cards and chips in motion. */
    public static final int TIME_MOTION = 2;
    /** Index into {@link #timings()}: the apparition renderer. */
    public static final int TIME_APPARITIONS = 3;
    /** Index into {@link #timings()}: the display transform where the frame changed. */
    public static final int TIME_DISPLAY = 4;
    /** Index into {@link #timings()}: grain and packing of the whole frame. */
    public static final int TIME_PACK = 5;
    /** Number of entries of {@link #timings()}. */
    public static final int TIME_COUNT = 6;

    private static final int ROOM = ApparitionFrame.ROOM_CHANNELS;
    private static final int LIGHT = ApparitionFrame.LIGHT_CHANNELS;
    private static final int PACK_BAND_ROWS = 8;
    private static final int RED_SHIFT = 16;
    private static final int GREEN_SHIFT = 8;
    private static final float ROUND = 0.5f;
    private static final double HALF = 0.5;
    /** The opacity the pack's spill layers were rendered at (the manifest's "opacity / 0.66"). */
    private static final double SPILL_REFERENCE_OPACITY = 0.66;

    private final StagePack pack;
    private final int width;
    private final int height;
    private final RenderPool pool;
    private final DisplayTransform display;
    private final ApparitionClock apparitionClock;
    private final PhysicalLayer physical;
    private final MotionLayer motion;
    private ApparitionRenderer apparitions = new NoApparitions();

    private final float[] room;
    private final float[] light;
    private final float[] displayCache;
    private final float[] gain;
    private final float[][] rowScratch;

    private final TileMask roomDirty;
    private final TileMask displayDirty;
    private final TileMask motionMask;
    private final TileMask previousMotionMask;
    private final TileMask lightMask;
    private final TileMask previousLightMask;

    private final ApparitionFrame apparitionFrame;
    private final Stage.Slot[] slotValues = Stage.Slot.values();
    private final int[] farToNear;
    private final SpillLamps spill;
    private final double birthSeconds;
    private final double dissolveSeconds;
    private final double opacityRatio;
    private final double shimmerPixels;
    private final double shimmerFrequency;
    private final double shimmerSpeed;

    private double grain = 1;
    private boolean stale = true;
    private final long[] timings = new long[TIME_COUNT];

    private final ComposePass composePass = new ComposePass();
    private final ClearLightPass clearLightPass = new ClearLightPass();
    private final DisplayPass displayPass = new DisplayPass();
    private final PackPass packPass = new PackPass();

    /**
     * Creates a renderer.
     *
     * @param pack the asset pack
     * @param threads the number of threads to render with, the calling thread included
     */
    public StageRenderer(StagePack pack, int threads) {
        this.pack = pack;
        this.width = pack.width();
        this.height = pack.height();
        this.pool = new RenderPool(threads);
        Manifest manifest = pack.manifest();
        this.display = new DisplayTransform(manifest);
        this.apparitionClock = new ApparitionClock(manifest);
        this.physical = new PhysicalLayer(pack);
        this.motion = new MotionLayer(pack, this.pool, this.physical);

        int pixels = this.width * this.height;
        this.room = new float[pixels * ROOM];
        this.light = new float[pixels * LIGHT];
        this.displayCache = new float[pixels * ROOM];
        this.gain = new float[pixels];
        this.roomDirty = new TileMask(this.width, this.height);
        this.displayDirty = new TileMask(this.width, this.height);
        this.motionMask = new TileMask(this.width, this.height);
        this.previousMotionMask = new TileMask(this.width, this.height);
        this.lightMask = new TileMask(this.width, this.height);
        this.previousLightMask = new TileMask(this.width, this.height);
        this.rowScratch = new float[this.roomDirty.rows()][this.width * ROOM];

        this.apparitionFrame = new ApparitionFrame(pack, this.pool, this.room, this.light, this.lightMask);
        this.spill = new SpillLamps(pack.slotCount());
        this.farToNear = farToNear(pack);
        this.birthSeconds = manifest.number("apparition.birth");
        this.dissolveSeconds = manifest.number("apparition.dissolve");
        this.opacityRatio = manifest.number("apparition.opacity") / SPILL_REFERENCE_OPACITY;
        this.shimmerPixels = manifest.number("shimmer.pixels");
        this.shimmerFrequency = manifest.number("shimmer.frequency");
        this.shimmerSpeed = manifest.number("shimmer.speed");
    }

    /** Slot indices ordered by the distance of their apparition from the camera, farthest first. */
    private static int[] farToNear(StagePack pack) {
        int count = pack.slotCount();
        Integer[] order = new Integer[count];
        double[] distance = new double[count];
        for (int slot = 0; slot < count; slot++) {
            order[slot] = slot;
            double[] root = pack.slot(slot).apparitionRoot();
            double dx = root[0] - pack.camera().position(0);
            double dy = root[1] - pack.camera().position(1);
            double dz = root[2] - pack.camera().position(2);
            distance[slot] = dx * dx + dy * dy + dz * dz;
        }
        Arrays.sort(order, (a, b) -> Double.compare(distance[b], distance[a]));
        int[] result = new int[count];
        for (int i = 0; i < count; i++) {
            result[i] = order[i];
        }
        return result;
    }

    /**
     * Sets the renderer that draws the apparitions.
     *
     * @param renderer the renderer; {@link NoApparitions} draws none
     */
    public void setApparitionRenderer(ApparitionRenderer renderer) {
        this.apparitions = renderer;
        invalidate();
    }

    /**
     * Scales the film grain.
     *
     * @param scale 1 for the manifest's grain amount, 0 for none (as in the reference frames)
     */
    public void setGrain(double scale) {
        this.grain = scale;
    }

    /** Makes the next frame compose everything again instead of only what changed. */
    public void invalidate() {
        this.stale = true;
    }

    /**
     * The pack this renderer draws.
     *
     * @return the pack
     */
    public StagePack pack() {
        return this.pack;
    }

    /**
     * The number of threads this renderer works with.
     *
     * @return the thread count
     */
    public int threads() {
        return this.pool.threads();
    }

    /**
     * The room of the last frame in scene-linear light, before the
     * apparitions and the display transform: three floats per pixel.
     *
     * @return the buffer; read only
     */
    public float[] room() {
        return this.room;
    }

    /**
     * How long each stage of the last frame took.
     *
     * @return nanoseconds, indexed by the {@code TIME_} constants; shared, do not modify
     */
    public long[] timings() {
        return this.timings;
    }

    /**
     * The fraction of the frame whose linear light changed in the last frame
     * and went through the display transform again.
     *
     * @return 0..1
     */
    public double changedFraction() {
        return this.displayDirty.count() / (double) (this.displayDirty.rows() * this.displayDirty.columns());
    }

    /**
     * Renders a frame.
     *
     * @param state the table at one moment of the stage clock
     * @param out receives the frame: {@code width * height} pixels, row 0 first, 0xRRGGBB
     */
    public void render(FrameState state, int[] out) {
        if (out.length != this.width * this.height) {
            throw new IllegalArgumentException("the output must hold " + this.width + " x " + this.height + " pixels");
        }
        long start = System.nanoTime();

        // 1. What stands and what changed.
        evaluateApparitions(state);
        if (this.stale) {
            this.physical.forget();
        }
        this.physical.build(state, this.spill);
        this.roomDirty.clear();
        if (this.stale) {
            this.roomDirty.markAll();
            this.previousLightMask.markAll();
            this.stale = false;
        }
        else {
            this.physical.markChanges(this.roomDirty);
            this.roomDirty.add(this.previousMotionMask);
        }
        long prepared = System.nanoTime();

        // 2. The physical layer, where it is stale.
        this.pool.run(this.roomDirty.rows(), this.composePass);
        long composed = System.nanoTime();

        // 3. Things in motion, over it.
        this.motionMask.clear();
        this.motion.render(state, this.spill, this.room, this.motionMask);
        long moved = System.nanoTime();

        // 4. The apparitions write light and veil into a layer that is clear on entry.
        this.pool.run(this.previousLightMask.rows(), this.clearLightPass);
        this.lightMask.clear();
        this.apparitions.render(this.apparitionFrame);
        long haunted = System.nanoTime();

        // 5. The display transform wherever the linear frame differs from the cached display image.
        this.displayDirty.clear();
        this.displayDirty.add(this.roomDirty);
        this.displayDirty.add(this.motionMask);
        this.displayDirty.add(this.previousLightMask);
        this.displayDirty.add(this.lightMask);
        this.displayPass.time = state.clock();
        this.pool.run(this.displayDirty.rows(), this.displayPass);
        long displayed = System.nanoTime();

        // 6. Grain over the whole frame, packed to 8 bits.
        this.packPass.out = out;
        this.packPass.frame = this.display.grainFrame(state.clock());
        this.packPass.scale = (float) this.grain;
        this.pool.run((this.height + PACK_BAND_ROWS - 1) / PACK_BAND_ROWS, this.packPass);
        this.packPass.out = null;
        long packed = System.nanoTime();

        this.previousMotionMask.copyFrom(this.motionMask);
        this.previousLightMask.copyFrom(this.lightMask);

        this.timings[TIME_PREPARE] = prepared - start;
        this.timings[TIME_PHYSICAL] = composed - prepared;
        this.timings[TIME_MOTION] = moved - composed;
        this.timings[TIME_APPARITIONS] = haunted - moved;
        this.timings[TIME_DISPLAY] = displayed - haunted;
        this.timings[TIME_PACK] = packed - displayed;
    }

    /**
     * Works out which apparitions stand in this frame and how strong each
     * is, for the apparition renderer and for the spill light.
     */
    private void evaluateApparitions(FrameState state) {
        double time = state.clock();
        this.apparitionFrame.begin(state);
        this.spill.clear();
        for (int slot : this.farToNear) {
            String card = state.card(slot);
            if (!state.hasApparition(slot) || !this.pack.isFace(card) || !state.isFaceUp(slot)
                    || state.motion(slot) != FrameState.MOTION_NONE) {
                continue;
            }
            double age = time - state.riseStart(slot);
            if (age < 0) {
                continue;
            }
            double birth = ColorMath.smooth(age / this.birthSeconds);
            double dissolveStart = state.dissolveStart(slot);
            double dissolve = Double.isNaN(dissolveStart) ? 0
                    : ColorMath.clamp01((time - dissolveStart) / this.dissolveSeconds);
            if (dissolve >= 1) {
                continue;
            }
            double highlight = state.highlightAt(slot, time);
            double gainFactor = highlight >= 0
                    ? 1 + (StageTiming.HIGHLIGHT_WINNER_GAIN - 1) * highlight
                    : 1 + (1 - StageTiming.HIGHLIGHT_OTHER_GAIN) * highlight;
            double phase = this.pack.slot(slot).apparitionPhase();
            double flicker = this.apparitionClock.flicker(time, phase, age, birth);
            this.apparitionFrame.add().set(this.slotValues[slot], card, age, birth, dissolve, highlight,
                    gainFactor, flicker);
            this.spill.set(slot, birth * (1 - dissolve) * this.opacityRatio * flicker * gainFactor,
                    this.pack.kindOf(card));
        }
    }

    /** Stops the renderer's threads. */
    @Override
    public void close() {
        this.pool.close();
    }

    /** Composes the physical layer in the marked tiles of one tile row. */
    private final class ComposePass implements RenderPool.Bands {
        @Override
        public void run(int row) {
            TileMask mask = StageRenderer.this.roomDirty;
            int y0 = row * TileMask.TILE;
            int y1 = Math.min(StageRenderer.this.height, y0 + TileMask.TILE);
            int column = mask.nextMarked(row, 0);
            while (column < mask.columns()) {
                int end = mask.nextUnmarked(row, column);
                StageRenderer.this.physical.compose(StageRenderer.this.room, column * TileMask.TILE, y0,
                        Math.min(StageRenderer.this.width, end * TileMask.TILE), y1);
                column = mask.nextMarked(row, end);
            }
        }
    }

    /** Zeroes the light layer where the previous frame's apparitions wrote. */
    private final class ClearLightPass implements RenderPool.Bands {
        @Override
        public void run(int row) {
            TileMask mask = StageRenderer.this.previousLightMask;
            int y0 = row * TileMask.TILE;
            int y1 = Math.min(StageRenderer.this.height, y0 + TileMask.TILE);
            int column = mask.nextMarked(row, 0);
            while (column < mask.columns()) {
                int end = mask.nextUnmarked(row, column);
                int x0 = column * TileMask.TILE;
                int x1 = Math.min(StageRenderer.this.width, end * TileMask.TILE);
                for (int y = y0; y < y1; y++) {
                    int from = LIGHT * (y * StageRenderer.this.width + x0);
                    Arrays.fill(StageRenderer.this.light, from, from + LIGHT * (x1 - x0), 0f);
                }
                column = mask.nextMarked(row, end);
            }
        }
    }

    /**
     * Runs the display transform in the marked tiles of one tile row. Where
     * the apparitions wrote, their layer is first laid over the room:
     * {@code out = room(x + bend) * (1 - veil) + light}, with the bend the
     * heat shimmer of the manifest.
     */
    private final class DisplayPass implements RenderPool.Bands {
        private double time;

        @Override
        public void run(int row) {
            TileMask mask = StageRenderer.this.displayDirty;
            TileMask lit = StageRenderer.this.lightMask;
            int y0 = row * TileMask.TILE;
            int y1 = Math.min(StageRenderer.this.height, y0 + TileMask.TILE);
            int column = mask.nextMarked(row, 0);
            while (column < mask.columns()) {
                // A run of tiles that are all with or all without apparition light.
                boolean withLight = lit.isMarked(row, column);
                int end = column + 1;
                while (end < mask.columns() && mask.isMarked(row, end) && lit.isMarked(row, end) == withLight) {
                    end++;
                }
                int x0 = column * TileMask.TILE;
                int x1 = Math.min(StageRenderer.this.width, end * TileMask.TILE);
                for (int y = y0; y < y1; y++) {
                    int pixel = y * StageRenderer.this.width + x0;
                    if (withLight) {
                        float[] scratch = StageRenderer.this.rowScratch[row];
                        combine(y, x0, x1, scratch);
                        StageRenderer.this.display.convert(scratch, 0, pixel, x1 - x0,
                                StageRenderer.this.displayCache, StageRenderer.this.gain);
                    }
                    else {
                        StageRenderer.this.display.convert(StageRenderer.this.room, ROOM * pixel, pixel, x1 - x0,
                                StageRenderer.this.displayCache, StageRenderer.this.gain);
                    }
                }
                column = mask.nextMarked(row, end);
            }
        }

        private void combine(int y, int x0, int x1, float[] scratch) {
            float[] roomBuffer = StageRenderer.this.room;
            float[] lightBuffer = StageRenderer.this.light;
            int w = StageRenderer.this.width;
            // The shimmer counts rows from the bottom of the frame, as the 3D runtime's uv does.
            double fromBottom = StageRenderer.this.height - (y + HALF);
            float bend = (float) (Math.sin(fromBottom * StageRenderer.this.shimmerFrequency
                    - this.time * StageRenderer.this.shimmerSpeed) * StageRenderer.this.shimmerPixels);
            int rowStart = ROOM * y * w;
            int target = 0;
            for (int x = x0; x < x1; x++, target += ROOM) {
                int l = LIGHT * (y * w + x);
                float veil = lightBuffer[l + 3];
                if (veil <= 0f) {
                    int r = rowStart + ROOM * x;
                    scratch[target] = roomBuffer[r] + lightBuffer[l];
                    scratch[target + 1] = roomBuffer[r + 1] + lightBuffer[l + 1];
                    scratch[target + 2] = roomBuffer[r + 2] + lightBuffer[l + 2];
                    continue;
                }
                float position = x + bend * veil;
                position = position < 0f ? 0f : Math.min(position, w - 1);
                int left = (int) position;
                int right = Math.min(w - 1, left + 1);
                float fraction = position - left;
                int a = rowStart + ROOM * left;
                int b = rowStart + ROOM * right;
                float rest = 1f - veil;
                scratch[target] = (roomBuffer[a] + (roomBuffer[b] - roomBuffer[a]) * fraction) * rest
                        + lightBuffer[l];
                scratch[target + 1] = (roomBuffer[a + 1] + (roomBuffer[b + 1] - roomBuffer[a + 1]) * fraction) * rest
                        + lightBuffer[l + 1];
                scratch[target + 2] = (roomBuffer[a + 2] + (roomBuffer[b + 2] - roomBuffer[a + 2]) * fraction) * rest
                        + lightBuffer[l + 2];
            }
        }
    }

    /** Adds the film grain to the cached display image and packs a band of rows to 0xRRGGBB. */
    private final class PackPass implements RenderPool.Bands {
        private int[] out;
        private int frame;
        private float scale;

        @Override
        public void run(int band) {
            float[] cache = StageRenderer.this.displayCache;
            float[] gains = StageRenderer.this.gain;
            int[] target = this.out;
            int from = band * PACK_BAND_ROWS * StageRenderer.this.width;
            int to = Math.min(StageRenderer.this.height, (band + 1) * PACK_BAND_ROWS) * StageRenderer.this.width;
            int k = ROOM * from;
            if (this.scale <= 0f) {
                for (int p = from; p < to; p++, k += ROOM) {
                    target[p] = (toByte(cache[k]) << RED_SHIFT) | (toByte(cache[k + 1]) << GREEN_SHIFT)
                            | toByte(cache[k + 2]);
                }
                return;
            }
            for (int p = from; p < to; p++, k += ROOM) {
                float noise = DisplayTransform.grainNoise(p, this.frame) * gains[p] * this.scale;
                target[p] = (toByte(cache[k] + noise) << RED_SHIFT) | (toByte(cache[k + 1] + noise) << GREEN_SHIFT)
                        | toByte(cache[k + 2] + noise);
            }
        }

        private int toByte(float steps) {
            float clamped = steps < 0f ? 0f : Math.min(steps, DisplayTransform.STEPS);
            return (int) (clamped + ROUND);
        }
    }
}
