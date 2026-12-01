package view.stage;

/**
 * Things in motion: cards dealt, turned and collected, and chips sliding
 * between spots. They are drawn analytically every frame, over the settled
 * physical layer, farthest from the camera first: each one motion-blurred
 * ({@link MotionBlur}), with its soft shadow, and cross-faded into the exact
 * settled sprite at the ends of its motion ({@link MovingCard},
 * {@link MovingChips}).
 */
final class MotionLayer {
    private static final int KIND_CARD = 0;
    private static final int KIND_CHIPS = 1;

    private final StagePack pack;
    private final RenderPool pool;
    private final MotionBlur blur;
    private final MovingCard card;
    private final MovingChips chips;

    // The moving objects of the frame, far to near.
    private final int[] objectKind;
    private final int[] objectIndex;
    private final int[] objectColumn;
    private final double[] objectDepth;
    private int objectCount;

    MotionLayer(StagePack pack, RenderPool pool, PhysicalLayer physical) {
        this.pack = pack;
        this.pool = pool;
        this.blur = new MotionBlur(pack);
        this.card = new MovingCard(pack, physical, this.blur);
        this.chips = new MovingChips(pack, this.blur);
        int capacity = pack.slotCount() + FrameState.MAX_MOVES * pack.columnCount();
        this.objectKind = new int[capacity];
        this.objectIndex = new int[capacity];
        this.objectColumn = new int[capacity];
        this.objectDepth = new double[capacity];
    }

    /**
     * Draws everything that moves in a frame over the room.
     *
     * @param state the table state
     * @param spill the lamps of the standing apparitions: strength and kind per slot
     * @param room the linear room buffer, three values per pixel
     * @param touched receives the rectangles that were drawn into
     */
    void render(FrameState state, SpillLamps spill, float[] room, TileMask touched) {
        collect(state);
        this.blur.setRoom(room);
        for (int i = 0; i < this.objectCount; i++) {
            if (this.objectKind[i] == KIND_CARD) {
                if (this.card.prepare(state, this.objectIndex[i], spill)) {
                    this.pool.run(this.card.bands(), this.card);
                    this.card.mark(touched);
                }
            }
            else if (this.chips.prepare(state, this.objectIndex[i], this.objectColumn[i], spill)) {
                this.pool.run(this.chips.bands(), this.chips);
                this.chips.mark(touched);
            }
        }
        this.card.release();
        this.chips.release();
        this.blur.setRoom(null);
    }

    /** Lists the moving objects of the frame, farthest from the camera first. */
    private void collect(FrameState state) {
        this.objectCount = 0;
        for (int slot = 0; slot < state.slotCount(); slot++) {
            if (state.card(slot) != null && state.motion(slot) != FrameState.MOTION_NONE) {
                insert(KIND_CARD, slot, 0, this.card.depth(state, slot));
            }
        }
        for (int move = 0; move < FrameState.MAX_MOVES; move++) {
            if (!state.moveActive(move)) {
                continue;
            }
            for (int column = 0; column < this.pack.columnCount(); column++) {
                if (state.moveColumn(move, column) > 0) {
                    // Columns of one group keep the paint order of a spot: back row first.
                    insert(KIND_CHIPS, move, column, this.chips.depth(state, move, column));
                }
            }
        }
    }

    private void insert(int kind, int index, int column, double depth) {
        int at = this.objectCount;
        while (at > 0 && this.objectDepth[at - 1] > depth) {
            this.objectKind[at] = this.objectKind[at - 1];
            this.objectIndex[at] = this.objectIndex[at - 1];
            this.objectColumn[at] = this.objectColumn[at - 1];
            this.objectDepth[at] = this.objectDepth[at - 1];
            at--;
        }
        this.objectKind[at] = kind;
        this.objectIndex[at] = index;
        this.objectColumn[at] = column;
        this.objectDepth[at] = depth;
        this.objectCount++;
    }
}
