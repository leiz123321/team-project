package interface_adapter.view_history;

import java.util.List;

/**
 * One street of a past hand, ready to be shown: the community cards that
 * were revealed on it and, in order, a sentence for everything that happened
 * on it.
 */
public final class HandStreetView {

    /** The street before any community card is revealed. */
    public static final String PREFLOP = "PREFLOP";

    /** The street on which the first three community cards are revealed. */
    public static final String FLOP = "FLOP";

    /** The street on which the fourth community card is revealed. */
    public static final String TURN = "TURN";

    /** The street on which the fifth community card is revealed. */
    public static final String RIVER = "RIVER";

    /** The end of a hand in which the players' cards are compared. */
    public static final String SHOWDOWN = "SHOWDOWN";

    private final String street;
    private final String title;
    private final List<String> cards;
    private final List<String> cardIds;
    private final List<String> lines;

    /**
     * Creates a street of a hand. The cards are given as text and as picture
     * ids; the presenter keeps the two forms in step.
     *
     * @param street which street: {@link #PREFLOP}, {@link #FLOP},
     *        {@link #TURN}, {@link #RIVER}, or {@link #SHOWDOWN}
     * @param title the street as a heading, such as "Flop"
     * @param cards the community cards revealed on this street, as text
     * @param cardIds the picture ids of those cards
     * @param lines what happened on this street, one sentence per event
     * @throws IllegalArgumentException if an argument is null
     * @throws NullPointerException if a list contains null
     */
    public HandStreetView(String street, String title, List<String> cards, List<String> cardIds,
                          List<String> lines) {
        if (street == null || title == null || cards == null || cardIds == null || lines == null) {
            throw new IllegalArgumentException("arguments must not be null");
        }
        this.street = street;
        this.title = title;
        this.cards = List.copyOf(cards);
        this.cardIds = List.copyOf(cardIds);
        this.lines = List.copyOf(lines);
    }

    /**
     * Returns which street this is: {@link #PREFLOP}, {@link #FLOP},
     * {@link #TURN}, {@link #RIVER}, or {@link #SHOWDOWN}.
     */
    public String getStreet() {
        return this.street;
    }

    /**
     * Returns the street as a heading: "Preflop", "Flop", "Turn", "River", or
     * "Showdown".
     */
    public String getTitle() {
        return this.title;
    }

    /**
     * Returns the community cards that were revealed on this street, as text
     * such as "A♠", as a list that cannot be changed: three on the flop, one
     * on the turn and on the river, and none otherwise.
     */
    public List<String> getCards() {
        return this.cards;
    }

    /**
     * Returns the picture ids of the community cards that were revealed on
     * this street, such as "AS", as a list that cannot be changed.
     */
    public List<String> getCardIds() {
        return this.cardIds;
    }

    /**
     * Returns what happened on this street, in order, one sentence per event
     * and without full stops, for example "You raise to 60". The list cannot
     * be changed. It is empty for a street on which nobody could act any
     * more because a player was all in.
     */
    public List<String> getLines() {
        return this.lines;
    }
}
