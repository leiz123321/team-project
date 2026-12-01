package interface_adapter.view_history;

import java.util.List;

/**
 * One player of a past hand, ready to be shown: the name, the hole cards, and
 * how the hand went for that player.
 */
public final class HandPlayerView {
    private final String name;
    private final List<String> cards;
    private final List<String> cardIds;
    private final int chipChange;
    private final String chipChangeText;
    private final boolean winner;

    /**
     * Creates a player of a hand. The cards are given as text and as picture
     * ids, and the chip change as a number and as the text that shows it; the
     * presenter keeps the two forms in step.
     *
     * @param name the player's name
     * @param cards the player's hole cards as text, such as "A♠"
     * @param cardIds the picture ids of the hole cards, such as "AS"
     * @param chipChange how many chips the player won (positive) or lost
     *        (negative)
     * @param chipChangeText the chip change with its sign, such as "+120"
     * @param winner true if this player won the whole pot
     * @throws IllegalArgumentException if a text or a list is null
     * @throws NullPointerException if a list contains null
     */
    public HandPlayerView(String name, List<String> cards, List<String> cardIds, int chipChange,
                          String chipChangeText, boolean winner) {
        if (name == null || cards == null || cardIds == null || chipChangeText == null) {
            throw new IllegalArgumentException("name, cards, cardIds, and chipChangeText must not be null");
        }
        this.name = name;
        this.cards = List.copyOf(cards);
        this.cardIds = List.copyOf(cardIds);
        this.chipChange = chipChange;
        this.chipChangeText = chipChangeText;
        this.winner = winner;
    }

    public String getName() {
        return this.name;
    }

    /**
     * Returns the player's hole cards as text, such as "A♠", as a list that
     * cannot be changed.
     */
    public List<String> getCards() {
        return this.cards;
    }

    /**
     * Returns the picture ids of the player's hole cards, such as "AS", as a
     * list that cannot be changed.
     */
    public List<String> getCardIds() {
        return this.cardIds;
    }

    /**
     * Returns how many chips the player won (positive) or lost (negative) in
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
     * Returns whether this player won the whole pot. Nobody did if the pot
     * was split.
     */
    public boolean isWinner() {
        return this.winner;
    }
}
