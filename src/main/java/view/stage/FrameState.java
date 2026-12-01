package view.stage;

import java.util.Arrays;

/**
 * Everything the renderer needs to draw one frame: the stage clock and what
 * is on the table at that moment. Things in motion are described by when
 * their motion started and how long it lasts, so the picture is a pure
 * function of this state, and the renderer can also ask where something was a
 * fraction of a frame earlier (for motion blur).
 *
 * <p>{@link Stage} fills a state from its timeline; tools and tests may set
 * one up directly. Instances are plain mutable data and are not thread-safe.
 */
public final class FrameState {
    /** The card of a slot lies still. */
    public static final int MOTION_NONE = 0;
    /** The card slides face down from the deck to its slot. */
    public static final int MOTION_DEAL = 1;
    /** The card turns face up in its slot. */
    public static final int MOTION_TURN_UP = 2;
    /** The card turns face down in its slot. */
    public static final int MOTION_TURN_DOWN = 3;
    /** The card slides face down from its slot back to the deck. */
    public static final int MOTION_RETURN = 4;

    /** No dealer button on the table. */
    public static final int DEALER_NONE = -1;
    /** The dealer button lies in front of the human. */
    public static final int DEALER_HUMAN = 0;
    /** The dealer button lies in front of the opponent. */
    public static final int DEALER_OPPONENT = 1;

    /** Largest number of chip groups that can slide at the same time. */
    public static final int MAX_MOVES = 8;

    /** Marks a time that is not set: no apparition, no dissolve. */
    static final double NEVER = Double.NaN;
    /** A start time long ago: whatever started then has long finished. */
    static final double LONG_AGO = -1e9;

    private final int slotCount;
    private final int spotCount;
    private final int columnCount;

    private double clock;

    private final String[] card;
    private final boolean[] faceUp;
    private final int[] motion;
    private final double[] motionStart;
    private final double[] motionDuration;

    private final double[] riseStart;
    private final double[] dissolveStart;
    private final double[] highlightFrom;
    private final double[] highlightTo;
    private final double[] highlightStart;

    private final int[][] columnsFrom;
    private final int[][] columnsTo;
    private final double[] columnsChangeStart;
    private final double[] columnsChangeEnd;

    private int dealerFrom = DEALER_NONE;
    private int dealerTo = DEALER_NONE;
    private double dealerStart = LONG_AGO;

    private final boolean[] moveActive = new boolean[MAX_MOVES];
    private final int[] moveFrom = new int[MAX_MOVES];
    private final int[] moveTo = new int[MAX_MOVES];
    private final int[][] moveColumns;
    private final double[] moveStart = new double[MAX_MOVES];
    private final double[] moveDuration = new double[MAX_MOVES];
    private final boolean[] moveFadeIn = new boolean[MAX_MOVES];
    private final boolean[] moveFadeOut = new boolean[MAX_MOVES];

    /**
     * Creates the state of an empty table at clock 0.
     *
     * @param pack the pack the state is for (number of slots, spots and columns)
     */
    public FrameState(StagePack pack) {
        this.slotCount = pack.slotCount();
        this.spotCount = pack.spotCount();
        this.columnCount = pack.columnCount();
        this.card = new String[this.slotCount];
        this.faceUp = new boolean[this.slotCount];
        this.motion = new int[this.slotCount];
        this.motionStart = new double[this.slotCount];
        this.motionDuration = new double[this.slotCount];
        this.riseStart = new double[this.slotCount];
        this.dissolveStart = new double[this.slotCount];
        this.highlightFrom = new double[this.slotCount];
        this.highlightTo = new double[this.slotCount];
        this.highlightStart = new double[this.slotCount];
        this.columnsFrom = new int[this.spotCount][this.columnCount];
        this.columnsTo = new int[this.spotCount][this.columnCount];
        this.columnsChangeStart = new double[this.spotCount];
        this.columnsChangeEnd = new double[this.spotCount];
        this.moveColumns = new int[MAX_MOVES][this.columnCount];
        clear();
    }

    /** Empties the table: no cards, no apparitions, no chips, no dealer button, nothing in motion. */
    public void clear() {
        Arrays.fill(this.card, null);
        Arrays.fill(this.faceUp, false);
        Arrays.fill(this.motion, MOTION_NONE);
        Arrays.fill(this.motionStart, LONG_AGO);
        Arrays.fill(this.motionDuration, 0);
        Arrays.fill(this.riseStart, NEVER);
        Arrays.fill(this.dissolveStart, NEVER);
        Arrays.fill(this.highlightFrom, 0);
        Arrays.fill(this.highlightTo, 0);
        Arrays.fill(this.highlightStart, LONG_AGO);
        for (int spot = 0; spot < this.spotCount; spot++) {
            Arrays.fill(this.columnsFrom[spot], 0);
            Arrays.fill(this.columnsTo[spot], 0);
        }
        Arrays.fill(this.columnsChangeStart, LONG_AGO);
        Arrays.fill(this.columnsChangeEnd, LONG_AGO);
        this.dealerFrom = DEALER_NONE;
        this.dealerTo = DEALER_NONE;
        this.dealerStart = LONG_AGO;
        Arrays.fill(this.moveActive, false);
    }

    /**
     * Makes this state a copy of another one.
     *
     * @param other the state to copy; it must be for the same pack
     */
    public void copyFrom(FrameState other) {
        this.clock = other.clock;
        System.arraycopy(other.card, 0, this.card, 0, this.slotCount);
        System.arraycopy(other.faceUp, 0, this.faceUp, 0, this.slotCount);
        System.arraycopy(other.motion, 0, this.motion, 0, this.slotCount);
        System.arraycopy(other.motionStart, 0, this.motionStart, 0, this.slotCount);
        System.arraycopy(other.motionDuration, 0, this.motionDuration, 0, this.slotCount);
        System.arraycopy(other.riseStart, 0, this.riseStart, 0, this.slotCount);
        System.arraycopy(other.dissolveStart, 0, this.dissolveStart, 0, this.slotCount);
        System.arraycopy(other.highlightFrom, 0, this.highlightFrom, 0, this.slotCount);
        System.arraycopy(other.highlightTo, 0, this.highlightTo, 0, this.slotCount);
        System.arraycopy(other.highlightStart, 0, this.highlightStart, 0, this.slotCount);
        for (int spot = 0; spot < this.spotCount; spot++) {
            System.arraycopy(other.columnsFrom[spot], 0, this.columnsFrom[spot], 0, this.columnCount);
            System.arraycopy(other.columnsTo[spot], 0, this.columnsTo[spot], 0, this.columnCount);
        }
        System.arraycopy(other.columnsChangeStart, 0, this.columnsChangeStart, 0, this.spotCount);
        System.arraycopy(other.columnsChangeEnd, 0, this.columnsChangeEnd, 0, this.spotCount);
        this.dealerFrom = other.dealerFrom;
        this.dealerTo = other.dealerTo;
        this.dealerStart = other.dealerStart;
        System.arraycopy(other.moveActive, 0, this.moveActive, 0, MAX_MOVES);
        System.arraycopy(other.moveFrom, 0, this.moveFrom, 0, MAX_MOVES);
        System.arraycopy(other.moveTo, 0, this.moveTo, 0, MAX_MOVES);
        for (int move = 0; move < MAX_MOVES; move++) {
            System.arraycopy(other.moveColumns[move], 0, this.moveColumns[move], 0, this.columnCount);
        }
        System.arraycopy(other.moveStart, 0, this.moveStart, 0, MAX_MOVES);
        System.arraycopy(other.moveDuration, 0, this.moveDuration, 0, MAX_MOVES);
        System.arraycopy(other.moveFadeIn, 0, this.moveFadeIn, 0, MAX_MOVES);
        System.arraycopy(other.moveFadeOut, 0, this.moveFadeOut, 0, MAX_MOVES);
    }

    // -- Clock ----------------------------------------------------------------

    /**
     * The stage clock of this frame.
     *
     * @return the time in seconds
     */
    public double clock() {
        return this.clock;
    }

    /**
     * Sets the stage clock of this frame.
     *
     * @param seconds the time in seconds
     */
    public void setClock(double seconds) {
        this.clock = seconds;
    }

    // -- Cards ----------------------------------------------------------------

    /**
     * Number of card slots.
     *
     * @return the count
     */
    public int slotCount() {
        return this.slotCount;
    }

    /**
     * Puts a card in a slot, lying still.
     *
     * @param slot the slot index
     * @param cardId a face id, {@link StagePack#BACK}, or null for an empty slot
     * @param up whether the card lies face up
     */
    public void setCard(int slot, String cardId, boolean up) {
        this.card[slot] = cardId;
        this.faceUp[slot] = cardId != null && up;
        this.motion[slot] = MOTION_NONE;
        this.motionStart[slot] = LONG_AGO;
        this.motionDuration[slot] = 0;
        if (cardId == null || !up) {
            this.riseStart[slot] = NEVER;
            this.dissolveStart[slot] = NEVER;
        }
    }

    /**
     * The card in a slot.
     *
     * @param slot the slot index
     * @return a face id, {@link StagePack#BACK}, or null if the slot is empty
     */
    public String card(int slot) {
        return this.card[slot];
    }

    /**
     * Whether the card of a slot lies (or, while it moves, started) face up.
     *
     * @param slot the slot index
     * @return true if face up
     */
    public boolean isFaceUp(int slot) {
        return this.faceUp[slot];
    }

    /**
     * How the card of a slot moves.
     *
     * @param slot the slot index
     * @return one of the {@code MOTION_} constants
     */
    public int motion(int slot) {
        return this.motion[slot];
    }

    /**
     * When the motion of a slot's card started.
     *
     * @param slot the slot index
     * @return the stage time in seconds
     */
    public double motionStart(int slot) {
        return this.motionStart[slot];
    }

    /**
     * How long the motion of a slot's card lasts.
     *
     * @param slot the slot index
     * @return the duration in seconds
     */
    public double motionDuration(int slot) {
        return this.motionDuration[slot];
    }

    /**
     * Starts a motion of the card in a slot.
     *
     * @param slot the slot index
     * @param kind one of the {@code MOTION_} constants
     * @param start the stage time the motion starts at
     * @param duration how long it lasts, in seconds
     */
    public void startMotion(int slot, int kind, double start, double duration) {
        this.motion[slot] = kind;
        this.motionStart[slot] = start;
        this.motionDuration[slot] = duration;
    }

    /**
     * Ends the motion of the card in a slot: it lies still.
     *
     * @param slot the slot index
     */
    void endMotion(int slot) {
        this.motion[slot] = MOTION_NONE;
    }

    /**
     * Sets which way up the card of a slot lies, without touching anything else.
     *
     * @param slot the slot index
     * @param up whether the card lies face up
     */
    void setFaceUp(int slot, boolean up) {
        this.faceUp[slot] = up;
    }

    /**
     * Changes the face of the card in a slot (a card dealt as a back is revealed).
     *
     * @param slot the slot index
     * @param cardId the face id
     */
    void setFace(int slot, String cardId) {
        this.card[slot] = cardId;
    }

    // -- Apparitions ----------------------------------------------------------

    /**
     * Makes the apparition of a slot stand, steady and fully risen, as in the
     * reference frames of the pack.
     *
     * @param slot the slot index
     */
    public void raiseApparition(int slot) {
        this.riseStart[slot] = LONG_AGO;
        this.dissolveStart[slot] = NEVER;
    }

    /**
     * Makes the apparition of a slot begin to rise at a given time.
     *
     * @param slot the slot index
     * @param start the stage time the rise begins at
     */
    public void raiseApparitionAt(int slot, double start) {
        this.riseStart[slot] = start;
        this.dissolveStart[slot] = NEVER;
    }

    /**
     * Makes the apparition of a slot begin to dissolve at a given time.
     *
     * @param slot the slot index
     * @param start the stage time the dissolve begins at
     */
    public void dissolveApparitionAt(int slot, double start) {
        if (hasApparition(slot)) {
            this.dissolveStart[slot] = start;
        }
    }

    /**
     * Removes the apparition of a slot at once.
     *
     * @param slot the slot index
     */
    public void removeApparition(int slot) {
        this.riseStart[slot] = NEVER;
        this.dissolveStart[slot] = NEVER;
    }

    /**
     * Whether a slot has an apparition (rising, standing or dissolving, or
     * due to rise).
     *
     * @param slot the slot index
     * @return true if there is one
     */
    public boolean hasApparition(int slot) {
        return !Double.isNaN(this.riseStart[slot]);
    }

    /**
     * When the apparition of a slot began or will begin to rise.
     *
     * @param slot the slot index
     * @return the stage time, or NaN if the slot has no apparition
     */
    public double riseStart(int slot) {
        return this.riseStart[slot];
    }

    /**
     * When the apparition of a slot began to dissolve.
     *
     * @param slot the slot index
     * @return the stage time, or NaN if it is not dissolving
     */
    public double dissolveStart(int slot) {
        return this.dissolveStart[slot];
    }

    /**
     * Starts moving the highlight of a slot's apparition toward a target.
     *
     * @param slot the slot index
     * @param from the value it has now, -1..1
     * @param target 1 for a winner, -1 for an apparition that sinks back, 0 for neither
     * @param start the stage time the change starts at
     */
    public void setHighlight(int slot, double from, double target, double start) {
        this.highlightFrom[slot] = from;
        this.highlightTo[slot] = target;
        this.highlightStart[slot] = start;
    }

    /**
     * The highlight of a slot's apparition at a time: 1 for a winner fully
     * brightened, -1 for an apparition fully sunk back, 0 for neither.
     *
     * @param slot the slot index
     * @param time the stage time
     * @return the highlight, -1..1
     */
    public double highlightAt(int slot, double time) {
        double progress = ColorMath.smooth((time - this.highlightStart[slot]) / StageTiming.HIGHLIGHT_SECONDS);
        return ColorMath.mix(this.highlightFrom[slot], this.highlightTo[slot], progress);
    }

    // -- Chips ----------------------------------------------------------------

    /**
     * Number of chip spots.
     *
     * @return the count
     */
    public int spotCount() {
        return this.spotCount;
    }

    /**
     * Number of chip columns per spot.
     *
     * @return the count
     */
    public int columnCount() {
        return this.columnCount;
    }

    /**
     * Sets the chip columns of a spot at once.
     *
     * @param spot the spot index
     * @param columns chips per column, in denomination order
     */
    public void setColumns(int spot, int[] columns) {
        System.arraycopy(columns, 0, this.columnsFrom[spot], 0, this.columnCount);
        System.arraycopy(columns, 0, this.columnsTo[spot], 0, this.columnCount);
        this.columnsChangeStart[spot] = LONG_AGO;
        this.columnsChangeEnd[spot] = LONG_AGO;
    }

    /**
     * Starts a dissolve of a spot from the columns it shows to new columns.
     * If the spot is still dissolving, the dissolve it is in simply gets the
     * new target.
     *
     * @param spot the spot index
     * @param columns the new chips per column
     * @param start the stage time the dissolve starts at
     * @param end the stage time it is complete
     */
    void changeColumns(int spot, int[] columns, double start, double end) {
        if (start < this.columnsChangeEnd[spot]) {
            this.columnsChangeEnd[spot] = Math.max(this.columnsChangeEnd[spot], end);
        }
        else {
            System.arraycopy(this.columnsTo[spot], 0, this.columnsFrom[spot], 0, this.columnCount);
            this.columnsChangeStart[spot] = start;
            this.columnsChangeEnd[spot] = end;
        }
        System.arraycopy(columns, 0, this.columnsTo[spot], 0, this.columnCount);
    }

    /**
     * The chips a column of a spot showed before its current dissolve.
     *
     * @param spot the spot index
     * @param column the column index
     * @return the number of chips
     */
    public int columnFrom(int spot, int column) {
        return this.columnsFrom[spot][column];
    }

    /**
     * The chips a column of a spot shows, or will show when its dissolve is complete.
     *
     * @param spot the spot index
     * @param column the column index
     * @return the number of chips
     */
    public int column(int spot, int column) {
        return this.columnsTo[spot][column];
    }

    /**
     * How far a spot has dissolved from its old columns to its new ones.
     *
     * @param spot the spot index
     * @param time the stage time
     * @return 0 for the old columns, 1 for the new ones
     */
    public double columnsBlendAt(int spot, double time) {
        double start = this.columnsChangeStart[spot];
        double end = this.columnsChangeEnd[spot];
        if (time >= end) {
            return 1;
        }
        return ColorMath.smooth((time - start) / (end - start));
    }

    /**
     * Whether a spot is in the middle of a dissolve.
     *
     * @param spot the spot index
     * @param time the stage time
     * @return true while the dissolve runs
     */
    public boolean columnsChanging(int spot, double time) {
        return time < this.columnsChangeEnd[spot];
    }

    // -- Dealer button --------------------------------------------------------

    /**
     * Puts the dealer button somewhere at once.
     *
     * @param dealer one of the {@code DEALER_} constants
     */
    public void setDealer(int dealer) {
        this.dealerFrom = dealer;
        this.dealerTo = dealer;
        this.dealerStart = LONG_AGO;
    }

    /**
     * Starts a dissolve of the dealer button to another place.
     *
     * @param dealer one of the {@code DEALER_} constants
     * @param start the stage time the dissolve starts at
     */
    void changeDealer(int dealer, double start) {
        this.dealerFrom = this.dealerTo;
        this.dealerTo = dealer;
        this.dealerStart = start;
    }

    /**
     * Where the dealer button lies, or will lie when its dissolve is complete.
     *
     * @return one of the {@code DEALER_} constants
     */
    public int dealer() {
        return this.dealerTo;
    }

    /**
     * How visible a dealer button is at a time.
     *
     * @param who {@link #DEALER_HUMAN} or {@link #DEALER_OPPONENT}
     * @param time the stage time
     * @return its weight, 0..1
     */
    public double dealerWeightAt(int who, double time) {
        double progress = ColorMath.smooth((time - this.dealerStart) / StageTiming.DEALER_SECONDS);
        double weight = 0;
        if (this.dealerFrom == who) {
            weight += 1 - progress;
        }
        if (this.dealerTo == who) {
            weight += progress;
        }
        return weight;
    }

    // -- Sliding chips --------------------------------------------------------

    /**
     * Starts a group of chips sliding from one spot to another.
     *
     * @param from the spot the chips leave
     * @param to the spot they slide to
     * @param columns the chips per column of the group
     * @param start the stage time the slide starts at
     * @param duration how long it lasts, in seconds
     * @param fadeIn whether the group fades in as it leaves (it emerges from chips that stay)
     * @return the handle of the move, or -1 if too many groups are already sliding
     */
    public int startMove(int from, int to, int[] columns, double start, double duration, boolean fadeIn) {
        for (int move = 0; move < MAX_MOVES; move++) {
            if (!this.moveActive[move]) {
                this.moveActive[move] = true;
                this.moveFrom[move] = from;
                this.moveTo[move] = to;
                System.arraycopy(columns, 0, this.moveColumns[move], 0, this.columnCount);
                this.moveStart[move] = start;
                this.moveDuration[move] = duration;
                this.moveFadeIn[move] = fadeIn;
                this.moveFadeOut[move] = false;
                return move;
            }
        }
        return -1;
    }

    /**
     * Makes a sliding group fade out as it arrives (it merges into chips that are already there).
     *
     * @param move the handle of the move
     */
    void fadeOutMove(int move) {
        this.moveFadeOut[move] = true;
    }

    /**
     * Ends a slide.
     *
     * @param move the handle of the move
     */
    void endMove(int move) {
        this.moveActive[move] = false;
    }

    /**
     * Whether a move handle is in use.
     *
     * @param move the handle, 0 to {@link #MAX_MOVES} - 1
     * @return true while that group slides
     */
    public boolean moveActive(int move) {
        return this.moveActive[move];
    }

    /**
     * The spot a sliding group left.
     *
     * @param move the handle of the move
     * @return the spot index
     */
    public int moveFrom(int move) {
        return this.moveFrom[move];
    }

    /**
     * The spot a sliding group slides to.
     *
     * @param move the handle of the move
     * @return the spot index
     */
    public int moveTo(int move) {
        return this.moveTo[move];
    }

    /**
     * The chips in a column of a sliding group.
     *
     * @param move the handle of the move
     * @param column the column index
     * @return the number of chips
     */
    public int moveColumn(int move, int column) {
        return this.moveColumns[move][column];
    }

    /**
     * When a slide started.
     *
     * @param move the handle of the move
     * @return the stage time
     */
    public double moveStart(int move) {
        return this.moveStart[move];
    }

    /**
     * How long a slide lasts.
     *
     * @param move the handle of the move
     * @return the duration in seconds
     */
    public double moveDuration(int move) {
        return this.moveDuration[move];
    }

    /**
     * How visible a sliding group is at a point of its slide.
     *
     * @param move the handle of the move
     * @param progress the fraction of the slide's duration that has passed, 0..1
     * @return its weight, 0..1
     */
    public double moveWeightAt(int move, double progress) {
        double weight = 1;
        if (this.moveFadeIn[move]) {
            weight *= ColorMath.smooth(progress / StageTiming.MOVE_FADE_IN_END);
        }
        if (this.moveFadeOut[move]) {
            weight *= 1 - ColorMath.smooth((progress - StageTiming.MOVE_MERGE_START)
                    / (StageTiming.MOVE_MERGE_END - StageTiming.MOVE_MERGE_START));
        }
        return weight;
    }
}
