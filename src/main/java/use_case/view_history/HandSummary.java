package use_case.view_history;

import java.time.Instant;

/**
 * One line of the list of past hands: when the hand was played, how it ended
 * for the human player, and how many chips they won or lost.
 */
public final class HandSummary {
    private final String handId;
    private final Instant playedAt;
    private final HandResult result;
    private final int chipChange;

    /**
     * Creates a summary.
     *
     * @param handId the identifier of the hand, used to select it
     * @param playedAt when the hand was played
     * @param result how the hand ended for the human player
     * @param chipChange the chips the human player won (positive) or lost (negative)
     */
    public HandSummary(String handId, Instant playedAt, HandResult result, int chipChange) {
        this.handId = handId;
        this.playedAt = playedAt;
        this.result = result;
        this.chipChange = chipChange;
    }

    public String getHandId() {
        return this.handId;
    }

    public Instant getPlayedAt() {
        return this.playedAt;
    }

    public HandResult getResult() {
        return this.result;
    }

    public int getChipChange() {
        return this.chipChange;
    }
}
