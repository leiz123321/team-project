package view.stage;

/**
 * The apparitions: the ghostly relief figure that stands above every face-up
 * card, drawn on the CPU exactly as the 3D runtime draws it on the GPU
 * ({@code src/mirage.js}).
 *
 * <p>Per frame, for the apparitions that stand:
 * <ol>
 * <li>each is placed as {@code updateMirages} places it (float, sway, birth
 *     and dissolve, bust or full figure, ownership windows of the two rows
 *     that share the screen), and they are ordered far to near;</li>
 * <li>the beams between card and image are laid first;</li>
 * <li>then every body: for each frame pixel of its rectangle the four
 *     render pixels of the runtime (which draws at twice the frame size) are
 *     shaded - the view ray is cast into the frame of the image, meets the
 *     shell ({@link ApparitionTracer}) and each fragment is shaded by the
 *     ported fragment shader ({@link ApparitionShader}) - and their mean is
 *     laid over the layer, premultiplied;</li>
 * <li>then the dust motes.</li>
 * </ol>
 * The runtime's bloom pass adds nothing at these light levels (its threshold
 * lies above what one render pixel of an apparition can hold; RefCheck
 * measures that), so there is none here.
 *
 * <p>Beams and bodies are drawn in bands of a few rows by the threads of the
 * frame's pool. Apparitions whose rectangles do not touch are drawn in one
 * run of the pool; one that overlaps an earlier one waits for it, so that
 * the nearer is always laid over the farther. The picture is a pure function
 * of the frame: the same frame gives the same layer with any number of
 * threads. Nothing is allocated per frame.
 */
public final class Apparitions implements ApparitionRenderer {
    /** Render pixels shaded per frame pixel when the body is drawn as the runtime draws it: its 2 x 2. */
    public static final int FULL_SAMPLES = 4;
    /** Render pixels shaded per frame pixel at reduced sampling: the two on one diagonal. */
    public static final int REDUCED_SAMPLES = 2;
    /** Lowest sampling: a frame pixel is shaded once, in its middle. */
    public static final int LOWEST_SAMPLES = 1;

    private static final int BAND_ROWS = 4;
    /** At the lowest sampling a band casts the rays of a row above and below its own: taller bands waste less. */
    private static final int LOWEST_BAND_ROWS = 12;
    private static final int RECT = 4;
    private static final double HALF = 0.5;
    private static final String[] SHARED_ROWS = {"community_", "player_"};

    private final StagePack pack;
    private final Camera camera;
    private final ApparitionLook look;
    private final ApparitionClock clock;
    private final float[] across;
    private final ApparitionPose[] poses;
    private final int[] order;
    private final double[] distance;
    private final double[] centre;
    private final int[] rowMembers;
    private final ApparitionBeam[] beams;
    private final boolean[] beamShows;
    private final ApparitionMotes motes;
    private final ThreadLocal<ApparitionBody> bodies;
    private final PreparePass preparePass = new PreparePass();
    private final BeamPass beamPass = new BeamPass();
    private final BodyPass bodyPass = new BodyPass();
    /** The bands of the run in hand: whose they are, and their first row. */
    private final int[] bandOwner;
    private final int[] bandRow;
    private final int[] rect = new int[RECT];
    private boolean anisotropic = true;
    private volatile int samples = FULL_SAMPLES;
    private boolean drawBeams = true;
    private boolean drawBodies = true;
    private boolean drawMotes = true;

    private int count;
    private float[] light;
    private int width;
    private int bandRows = BAND_ROWS;

    /**
     * Creates the renderer of the apparitions of a pack.
     *
     * @param pack the asset pack
     */
    public Apparitions(StagePack pack) {
        this.pack = pack;
        this.camera = pack.camera();
        this.look = new ApparitionLook(pack.manifest());
        this.clock = new ApparitionClock(pack.manifest());
        this.across = ApparitionPose.buildAcross(this.look);
        int slots = pack.slotCount();
        this.poses = new ApparitionPose[slots];
        for (int i = 0; i < slots; i++) {
            this.poses[i] = new ApparitionPose();
        }
        this.order = new int[slots];
        this.distance = new double[slots];
        this.centre = new double[slots];
        this.rowMembers = new int[slots];
        this.beams = new ApparitionBeam[slots];
        for (int i = 0; i < slots; i++) {
            this.beams[i] = new ApparitionBeam(pack, this.look);
        }
        this.beamShows = new boolean[slots];
        int bands = slots * ((pack.height() + BAND_ROWS - 1) / BAND_ROWS);
        this.bandOwner = new int[bands];
        this.bandRow = new int[bands];
        this.motes = new ApparitionMotes(pack, this.look, this.across);
        this.bodies = ThreadLocal.withInitial(() -> new ApparitionBody(this.look, this.across, pack.manifest()));
    }

    /**
     * Chooses how the artwork is filtered: with the anisotropic rule the
     * pack documents for the faces (the default), or isotropically. A
     * measuring aid; the default is what matches the 3D runtime.
     *
     * @param on true for the anisotropic rule
     */
    public void setAnisotropic(boolean on) {
        this.anisotropic = on;
    }

    /**
     * Sets how densely the bodies are sampled. {@link #FULL_SAMPLES} is the
     * picture of the 3D runtime: every frame pixel is the mean of its four
     * render pixels, and where the outline of a body crosses one of them,
     * of that render pixel's four multisample positions. With
     * {@link #REDUCED_SAMPLES} a frame pixel away from the outline is the
     * mean of the two render pixels on one diagonal, and one on the outline
     * the mean of its four render pixels without multisampling: about half
     * the time, and a coarser rendering of the finest engraving. The room is
     * never affected. With {@link #LOWEST_SAMPLES} a frame pixel away from
     * the outline is shaded once, in its middle, and one on the outline as
     * at reduced sampling: about a third of the time of full sampling, and
     * the engraving a little softer still. Whoever shows the stage may lower
     * the sampling when frames take too long ({@link StagePanel} does); it
     * takes effect with the next frame.
     *
     * @param newSamples {@link #FULL_SAMPLES}, {@link #REDUCED_SAMPLES} or {@link #LOWEST_SAMPLES}
     */
    public void setSamples(int newSamples) {
        if (newSamples != FULL_SAMPLES && newSamples != REDUCED_SAMPLES && newSamples != LOWEST_SAMPLES) {
            throw new IllegalArgumentException("samples must be " + FULL_SAMPLES + ", " + REDUCED_SAMPLES + " or "
                    + LOWEST_SAMPLES);
        }
        this.samples = newSamples;
    }

    /**
     * How densely the bodies are sampled.
     *
     * @return {@link #FULL_SAMPLES}, {@link #REDUCED_SAMPLES} or {@link #LOWEST_SAMPLES}
     */
    public int samples() {
        return this.samples;
    }

    /**
     * Switches parts of the apparition on and off, for measurements against
     * single terms of the 3D runtime's picture.
     *
     * @param beams whether the beams between card and image are drawn
     * @param bodies whether the bodies are drawn
     * @param dust whether the dust motes are drawn
     */
    public void setParts(boolean beams, boolean bodies, boolean dust) {
        this.drawBeams = beams;
        this.drawBodies = bodies;
        this.drawMotes = dust;
    }

    @Override
    public void render(ApparitionFrame frame) {
        this.count = frame.count();
        if (this.count == 0) {
            return;
        }
        this.light = frame.light();
        this.width = frame.width();
        RenderPool pool = frame.pool();
        int sampling = this.samples;
        this.bandRows = sampling == LOWEST_SAMPLES ? LOWEST_BAND_ROWS : BAND_ROWS;
        for (int i = 0; i < this.count; i++) {
            this.poses[i].place(frame.apparition(i), this.pack, this.look, this.clock, frame.clock());
            this.poses[i].samples = sampling;
        }
        shareTheScreen();
        sortFarToNear();
        pool.run(this.count, this.preparePass);

        if (this.drawBeams) {
            for (int k = 0; k < this.count; k++) {
                this.beamShows[k] = this.beams[k].prepare(this.poses[this.order[k]]);
            }
            layInWaves(frame, pool, true);
        }
        if (this.drawBodies) {
            layInWaves(frame, pool, false);
        }
        if (this.drawMotes) {
            ApparitionTracer tracer = this.bodies.get().tracer();
            for (int k = 0; k < this.count; k++) {
                this.motes.draw(this.poses[this.order[k]], tracer, this.light, frame);
            }
        }
        this.light = null;
    }

    /**
     * Lays the beams or the bodies of the standing apparitions, far to
     * near. As many as do not overlap one another go into one run of the
     * pool; the first that overlaps one of them starts the next run.
     */
    private void layInWaves(ApparitionFrame frame, RenderPool pool, boolean beamsNotBodies) {
        RenderPool.Bands pass = beamsNotBodies ? this.beamPass : this.bodyPass;
        int first = 0;
        int bands = 0;
        for (int k = 0; k < this.count; k++) {
            if (!rectOf(k, beamsNotBodies)) {
                continue;
            }
            int x = this.rect[0];
            int y = this.rect[1];
            int columns = this.rect[2];
            int rows = this.rect[RECT - 1];
            for (int earlier = first; earlier < k; earlier++) {
                if (rectOf(earlier, beamsNotBodies) && this.rect[0] < x + columns && x < this.rect[0] + this.rect[2]
                        && this.rect[1] < y + rows && y < this.rect[1] + this.rect[RECT - 1]) {
                    pool.run(bands, pass);
                    first = k;
                    bands = 0;
                    break;
                }
            }
            for (int row = y; row < y + rows; row += this.bandRows) {
                this.bandOwner[bands] = k;
                this.bandRow[bands++] = row;
            }
            frame.touch(x, y, columns, rows);
        }
        pool.run(bands, pass);
    }

    /** The frame rectangle of the beam or the body of the k-th apparition from the far end; false if it is empty. */
    private boolean rectOf(int k, boolean beamNotBody) {
        if (beamNotBody) {
            ApparitionBeam beam = this.beams[k];
            this.rect[0] = beam.x();
            this.rect[1] = beam.y();
            this.rect[2] = beam.columns();
            this.rect[RECT - 1] = beam.rows();
            return this.beamShows[k];
        }
        ApparitionPose pose = this.poses[this.order[k]];
        this.rect[0] = pose.x0;
        this.rect[1] = pose.y0;
        this.rect[2] = pose.x1 - pose.x0;
        this.rect[RECT - 1] = pose.y1 - pose.y0;
        return pose.x1 > pose.x0 && pose.y1 > pose.y0;
    }

    /**
     * Screen-space ownership keeps neighbouring images from summing where
     * they meet: the apparitions of a row share the screen at the midpoints
     * between their projected centres.
     */
    private void shareTheScreen() {
        for (String prefix : SHARED_ROWS) {
            int members = 0;
            for (int i = 0; i < this.count; i++) {
                if (this.pack.slot(this.poses[i].slot).id().startsWith(prefix)) {
                    this.centre[i] = this.poses[i].centreOnScreen(this.camera);
                    // Insertion keeps the row ordered from left to right.
                    int at = members++;
                    while (at > 0 && this.centre[this.rowMembers[at - 1]] > this.centre[i]) {
                        this.rowMembers[at] = this.rowMembers[at - 1];
                        at--;
                    }
                    this.rowMembers[at] = i;
                }
            }
            for (int k = 0; k < members; k++) {
                ApparitionPose pose = this.poses[this.rowMembers[k]];
                double here = this.centre[this.rowMembers[k]];
                if (k > 0) {
                    pose.ownFrom = (this.centre[this.rowMembers[k - 1]] + here) * HALF;
                }
                if (k < members - 1) {
                    pose.ownTo = (this.centre[this.rowMembers[k + 1]] + here) * HALF;
                }
            }
        }
    }

    /** Farthest first: a nearer body lays its light over the ones behind it. */
    private void sortFarToNear() {
        for (int i = 0; i < this.count; i++) {
            ApparitionPose pose = this.poses[i];
            double dx = pose.rootX - this.camera.position(0);
            double dy = pose.rootY - this.camera.position(1);
            double dz = pose.rootZ - this.camera.position(2);
            this.distance[i] = dx * dx + dy * dy + dz * dz;
            int at = i;
            while (at > 0 && this.distance[this.order[at - 1]] < this.distance[i]) {
                this.order[at] = this.order[at - 1];
                at--;
            }
            this.order[at] = i;
        }
    }

    /** Expresses the view in the frame of each apparition and fills its tables; one apparition per band. */
    private final class PreparePass implements RenderPool.Bands {
        @Override
        public void run(int band) {
            Apparitions.this.poses[band].prepare(Apparitions.this.camera, Apparitions.this.look);
        }
    }

    /** Lays a few rows of a beam per band. */
    private final class BeamPass implements RenderPool.Bands {
        @Override
        public void run(int band) {
            ApparitionBeam beam = Apparitions.this.beams[Apparitions.this.bandOwner[band]];
            int from = Apparitions.this.bandRow[band];
            beam.draw(Apparitions.this.light, from, Math.min(beam.y() + beam.rows(), from + Apparitions.this.bandRows));
        }
    }

    /** Draws a few rows of a body per band. */
    private final class BodyPass implements RenderPool.Bands {
        @Override
        public void run(int band) {
            ApparitionPose pose = Apparitions.this.poses[Apparitions.this.order[Apparitions.this.bandOwner[band]]];
            int from = Apparitions.this.bandRow[band];
            ApparitionBody body = Apparitions.this.bodies.get();
            body.setAnisotropic(Apparitions.this.anisotropic);
            body.rows(pose, Apparitions.this.light, Apparitions.this.width, from,
                    Math.min(pose.y1, from + Apparitions.this.bandRows));
        }
    }
}
