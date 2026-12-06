package use_case.view_history;

/**
 * How a hand ended for the human player.
 */
public enum HandResult {

    /** The human player won the pot. */
    WON,

    /** The computer opponent won the pot. */
    LOST,

    /** The pot was split between the players. */
    SPLIT
}
