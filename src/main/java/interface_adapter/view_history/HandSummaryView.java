package interface_adapter.view_history;

import java.util.List;

import use_case.view_history.HandSummaryData;

/**
 * One line of the list of past hands, ready to be shown: when the hand was
 * played, how it went for the human player, and the cards.
 */
public final class HandSummaryView {

    /** The result of a hand the human player won. */
    public static final String WON = HandSummaryData.RESULT_WON;

    /** The result of a hand the human player lost. */
    public static final String LOST = HandSummaryData.RESULT_LOST;

    /** The result of a hand whose pot was split. */
    public static final String SPLIT = HandSummaryData.RESULT_SPLIT;

    private final String id;
    private final String playedAtText;
    private final String result;
    private final String resultText;
    private final int chipChange;
    private final String chipChangeText;
    private final List<String> humanCards;
    private final List<String> humanCardIds;
    private final List<String> boardCards;
    private final List<String> boardCardIds;

    /**
     * Creates a line. The chip change is given as a number and as the text
     * that shows it, and each group of cards as text and as picture ids; the
     * presenter keeps the two forms in step.
     *
     * @param id the id of the hand, to select it with
     * @param playedAtText when the hand was played, as the screen shows it
     * @param result {@link #WON}, {@link #LOST}, or {@link #SPLIT}
     * @param resultText the result as a word, such as "Won"
     * @param chipChange how many chips the human won (positive) or lost
     *        (negative)
     * @param chipChangeText the chip change with its sign, such as "+120"
     * @param humanCards the human's hole cards as text, such as "A♠"
     * @param humanCardIds the picture ids of the human's hole cards, such as "AS"
     * @param boardCards the community cards that were revealed, as text
     * @param boardCardIds the picture ids of those community cards
     * @throws IllegalArgumentException if a text or a list is null
     * @throws NullPointerException if a list contains null
     */
    public HandSummaryView(String id, String playedAtText, String result, String resultText, int chipChange,
                           String chipChangeText, List<String> humanCards, List<String> humanCardIds,
                           List<String> boardCards, List<String> boardCardIds) {
        if (id == null || playedAtText == null || result == null || resultText == null
                || chipChangeText == null) {
            throw new IllegalArgumentException("texts must not be null");
        }
        if (humanCards == null || humanCardIds == null || boardCards == null || boardCardIds == null) {
            throw new IllegalArgumentException("lists must not be null");
        }
        this.id = id;
        this.playedAtText = playedAtText;
        this.result = result;
        this.resultText = resultText;
        this.chipChange = chipChange;
        this.chipChangeText = chipChangeText;
        this.humanCards = List.copyOf(humanCards);
        this.humanCardIds = List.copyOf(humanCardIds);
        this.boardCards = List.copyOf(boardCards);
        this.boardCardIds = List.copyOf(boardCardIds);
    }

    /**
     * Returns the id of the hand. Pass it to the controller to select the
     * hand.
     */
    public String getId() {
        return this.id;
    }

    /**
     * Returns when the hand was played, in the time zone of the computer, for
     * example "2026-11-12 21:15".
     */
    public String getPlayedAtText() {
        return this.playedAtText;
    }

    /**
     * Returns how the hand went for the human: {@link #WON}, {@link #LOST},
     * or {@link #SPLIT}.
     */
    public String getResult() {
        return this.result;
    }

    /**
     * Returns the result as a word: "Won", "Lost", or "Split".
     */
    public String getResultText() {
        return this.resultText;
    }

    /**
     * Returns how many chips the human won (positive) or lost (negative) in
     * the hand.
     */
    public int getChipChange() {
        return this.chipChange;
    }

    /**
     * Returns the chip change with its sign, for example "+120" or "−40";
     * no change is "0".
     */
    public String getChipChangeText() {
        return this.chipChangeText;
    }

    /**
     * Returns the human's hole cards as text, such as "A♠", as a list that
     * cannot be changed.
     */
    public List<String> getHumanCards() {
        return this.humanCards;
    }

    /**
     * Returns the picture ids of the human's hole cards, such as "AS", as a
     * list that cannot be changed.
     */
    public List<String> getHumanCardIds() {
        return this.humanCardIds;
    }

    /**
     * Returns the community cards that were revealed, as text, as a list that
     * cannot be changed. It is empty for a hand that ended before the flop.
     */
    public List<String> getBoardCards() {
        return this.boardCards;
    }

    /**
     * Returns the picture ids of the community cards that were revealed, as a
     * list that cannot be changed.
     */
    public List<String> getBoardCardIds() {
        return this.boardCardIds;
    }
}
