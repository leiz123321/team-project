package view.stage;

/**
 * How long things take on the stage, in seconds of the stage clock. These are
 * the motion direction of the game; durations that belong to the apparition
 * itself (its birth and its dissolve) come from the manifest instead.
 */
public final class StageTiming {
    /** A dealt card: from the top of the deck to its slot. */
    public static final double DEAL_SECONDS = 0.42;
    /** A card turning over in its slot. */
    public static final double FLIP_SECONDS = 0.36;
    /** How long after a card has landed face up its apparition begins to rise. */
    public static final double RISE_DELAY_SECONDS = 0.12;
    /** A group of chips sliding from one spot to another. */
    public static final double CHIPS_SECONDS = 0.32;
    /** Winners' apparitions brightening and the others sinking back. */
    public static final double HIGHLIGHT_SECONDS = 0.5;
    /** The dealer button dissolving from one seat to the other. */
    public static final double DEALER_SECONDS = 0.3;
    /** A card turning face down before it is collected. */
    public static final double TURN_DOWN_SECONDS = 0.30;
    /** A collected card sliding back to the deck. */
    public static final double RETURN_SECONDS = 0.40;
    /** Delay between one card and the next when the cards are collected. */
    public static final double COLLECT_STAGGER_SECONDS = 0.07;
    /** Rest between a card turning face down and leaving for the deck. */
    public static final double COLLECT_REST_SECONDS = 0.03;

    /** A group that emerges from chips that stay behind fades in over this first fraction of its slide. */
    public static final double MOVE_FADE_IN_END = 0.22;
    /** The spot such a group leaves has dissolved to what remains at this fraction of the slide. */
    public static final double MOVE_LEAVE_END = 0.75;
    /** A group that joins chips already lying at its goal starts to merge into them at this fraction. */
    public static final double MOVE_MERGE_START = 0.50;
    /** The merge is complete at this fraction of the slide. */
    public static final double MOVE_MERGE_END = 0.92;

    /** Brightness of a highlighted winner's apparition relative to normal. */
    public static final double HIGHLIGHT_WINNER_GAIN = 1.2;
    /** Brightness of the other apparitions while winners are highlighted. */
    public static final double HIGHLIGHT_OTHER_GAIN = 0.5;

    private StageTiming() {
    }
}
