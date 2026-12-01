package view.stage;

/**
 * What an {@link ApparitionRenderer} receives for one frame.
 *
 * <p>The layer it writes into is premultiplied linear light plus the veil:
 * four floats per pixel, R G B and alpha, row 0 at the top, at the frame
 * size. It is all zero on entry. Every rectangle written must be reported
 * with {@link #touch}; the compositor combines and clears only those.
 */
public final class ApparitionFrame {
    /** Values per pixel of the room buffer. */
    public static final int ROOM_CHANNELS = 3;
    /** Values per pixel of the light layer. */
    public static final int LIGHT_CHANNELS = 4;

    private final StagePack pack;
    private final RenderPool pool;
    private final float[] room;
    private final float[] light;
    private final TileMask touched;
    private final ApparitionState[] apparitions;
    private int count;
    private double clock;
    private FrameState state;

    ApparitionFrame(StagePack pack, RenderPool pool, float[] room, float[] light, TileMask touched) {
        this.pack = pack;
        this.pool = pool;
        this.room = room;
        this.light = light;
        this.touched = touched;
        this.apparitions = new ApparitionState[pack.slotCount()];
        for (int i = 0; i < this.apparitions.length; i++) {
            this.apparitions[i] = new ApparitionState();
        }
    }

    void begin(FrameState frameState) {
        this.state = frameState;
        this.clock = frameState.clock();
        this.count = 0;
    }

    ApparitionState add() {
        return this.apparitions[this.count++];
    }

    /**
     * The stage clock of the frame, in seconds (not wrapped).
     *
     * @return the time
     */
    public double clock() {
        return this.clock;
    }

    /**
     * Number of apparitions to draw in this frame.
     *
     * @return the count
     */
    public int count() {
        return this.count;
    }

    /**
     * An apparition of this frame. They are listed far to near, the order
     * they must be drawn in.
     *
     * @param index 0 to {@link #count()} - 1
     * @return its state; valid during this call only
     */
    public ApparitionState apparition(int index) {
        return this.apparitions[index];
    }

    /**
     * Frame width.
     *
     * @return the width in pixels
     */
    public int width() {
        return this.pack.width();
    }

    /**
     * Frame height.
     *
     * @return the height in pixels
     */
    public int height() {
        return this.pack.height();
    }

    /**
     * The room behind the apparitions in scene-linear light: the plate, the
     * cards and chips, the spill light and whatever is in motion. Three
     * floats per pixel, row 0 at the top.
     *
     * @return the buffer; read only
     */
    public float[] room() {
        return this.room;
    }

    /**
     * The layer to write: premultiplied linear light and veil, four floats
     * per pixel, zero on entry.
     *
     * @return the buffer
     */
    public float[] light() {
        return this.light;
    }

    /**
     * Reports a rectangle of the light layer that was written. Parts outside
     * the frame are ignored.
     *
     * @param x left column
     * @param y top row
     * @param width width in pixels
     * @param height height in pixels
     */
    public void touch(int x, int y, int width, int height) {
        this.touched.mark(x, y, width, height);
    }

    /**
     * The asset pack: the manifest with every apparition constant, the face
     * artwork, and raw access to the mask and relief maps.
     *
     * @return the pack
     */
    public StagePack pack() {
        return this.pack;
    }

    /**
     * The compositor's thread pool, for splitting the work by apparition and by rows.
     *
     * @return the pool
     */
    public RenderPool pool() {
        return this.pool;
    }

    /**
     * The whole table state of the frame, for anything not covered above
     * (for example what lies in front of an apparition).
     *
     * @return the state; read only, valid during this call only
     */
    public FrameState state() {
        return this.state;
    }
}
