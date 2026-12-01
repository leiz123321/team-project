package use_case.view_history;

import java.util.List;

/**
 * One line of the list of past hands: when the hand was played, how it went
 * for the human player, and the cards.
 */
public final class HandSummaryData {

    /** The result of a hand the human player won. */
    public static final String RESULT_WON = "WON";

    /** The result of a hand the human player lost. */
    public static final String RESULT_LOST = "LOST";

    /** The result of a hand whose pot was split. */
    public static final String RESULT_SPLIT = "SPLIT";

    private final String id;
    private final String playedAt;
    private final int humanChipChange;
    private final String result;
    private final List<String> humanCards;
    private final List<String> boardCards;

    /**
     * Creates a summary.
     *
     * @param id the identifier of the hand's record
     * @param playedAt when the hand was played, as an ISO-8601 instant such as
     *        "2026-11-13T02:15:30Z"
     * @param humanChipChange how many chips the human won (positive) or lost
     *        (negative)
     * @param result {@link #RESULT_WON}, {@link #RESULT_LOST}, or
     *        {@link #RESULT_SPLIT}
     * @param humanCards the human's hole cards as text such as "A♠"
     * @param boardCards the community cards that were revealed, as text
     * @throws IllegalArgumentException if id, playedAt, result, or a list is null
     * @throws NullPointerException if a list contains null
     */
    public HandSummaryData(String id, String playedAt, int humanChipChange, String result,
                           List<String> humanCards, List<String> boardCards) {
        if (id == null || playedAt == null || result == null || humanCards == null || boardCards == null) {
            throw new IllegalArgumentException("id, playedAt, result, and the lists must not be null");
        }
        this.id = id;
        this.playedAt = playedAt;
        this.humanChipChange = humanChipChange;
        this.result = result;
        this.humanCards = List.copyOf(humanCards);
        this.boardCards = List.copyOf(boardCards);
    }

    public String getId() {
        return this.id;
    }

    /**
     * Returns when the hand was played, as an ISO-8601 instant such as
     * "2026-11-13T02:15:30Z".
     */
    public String getPlayedAt() {
        return this.playedAt;
    }

    /**
     * Returns how many chips the human won (positive) or lost (negative) in
     * the hand.
     */
    public int getHumanChipChange() {
        return this.humanChipChange;
    }

    /**
     * Returns how the hand went for the human: {@link #RESULT_WON},
     * {@link #RESULT_LOST}, or {@link #RESULT_SPLIT}.
     */
    public String getResult() {
        return this.result;
    }

    /**
     * Returns the human's hole cards as text, as a list that cannot be changed.
     */
    public List<String> getHumanCards() {
        return this.humanCards;
    }

    /**
     * Returns the community cards that were revealed, as text, as a list that
     * cannot be changed.
     */
    public List<String> getBoardCards() {
        return this.boardCards;
    }
}
