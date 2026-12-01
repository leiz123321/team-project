package use_case.calculate_equity;

import java.util.List;

/**
 * The output of the use case "Calculate the chance of winning": the cards the
 * chances are for, and the chances themselves.
 */
public final class CalculateEquityOutputData {
    private final List<String> holeCards;
    private final List<String> boardCards;
    private final String street;
    private final double win;
    private final double tie;
    private final double lose;
    private final boolean exact;

    /**
     * Creates the output.
     *
     * @param holeCards the user's two hole cards, each as the rank symbol
     *        followed by the suit symbol, for example "A♠" or "10♥"
     * @param boardCards the community cards, written the same way
     * @param street the betting round these cards belong to: "PREFLOP",
     *        "FLOP", "TURN", or "RIVER"
     * @param win the chance of winning, between 0 and 1
     * @param tie the chance of tying, between 0 and 1
     * @param lose the chance of losing, between 0 and 1
     * @param exact true if every possible outcome was counted; false if the
     *        chances were looked up in a table worked out ahead of time
     */
    public CalculateEquityOutputData(List<String> holeCards, List<String> boardCards, String street,
                                     double win, double tie, double lose, boolean exact) {
        this.holeCards = List.copyOf(holeCards);
        this.boardCards = List.copyOf(boardCards);
        this.street = street;
        this.win = win;
        this.tie = tie;
        this.lose = lose;
        this.exact = exact;
    }

    public List<String> getHoleCards() {
        return this.holeCards;
    }

    public List<String> getBoardCards() {
        return this.boardCards;
    }

    /**
     * Returns the betting round: "PREFLOP", "FLOP", "TURN", or "RIVER".
     */
    public String getStreet() {
        return this.street;
    }

    public double getWin() {
        return this.win;
    }

    public double getTie() {
        return this.tie;
    }

    public double getLose() {
        return this.lose;
    }

    /**
     * Returns the share of the pot the user can expect: the chance of winning
     * plus half the chance of tying.
     */
    public double getEquity() {
        return this.win + this.tie / 2;
    }

    /**
     * Returns true if every possible outcome was counted, and false if the
     * chances were looked up in a table worked out ahead of time.
     */
    public boolean isExact() {
        return this.exact;
    }
}
