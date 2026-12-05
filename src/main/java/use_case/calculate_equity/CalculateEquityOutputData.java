package use_case.calculate_equity;

import java.util.List;

/**
 * The output of the use case "Calculate the chance of winning": the cards the
 * chances are for, the chances themselves, how strong the two hole cards are
 * as a starting hand, and the hand the cards make once there are community
 * cards.
 *
 * <p>An output cannot be changed. A new one is made with a {@link Builder}.
 */
public final class CalculateEquityOutputData {
    private final List<String> holeCards;
    private final List<String> boardCards;
    private final List<String> opponentCards;
    private final String street;
    private final double win;
    private final double tie;
    private final double lose;
    private final boolean exact;
    private final int startingHandRank;
    private final int startingHandKinds;
    private final double shareOfWeakerHands;
    private final String handName;

    private CalculateEquityOutputData(Builder builder) {
        this.holeCards = builder.holeCards;
        this.boardCards = builder.boardCards;
        this.opponentCards = builder.opponentCards;
        this.street = builder.street;
        this.win = builder.win;
        this.tie = builder.tie;
        this.lose = builder.lose;
        this.exact = builder.exact;
        this.startingHandRank = builder.startingHandRank;
        this.startingHandKinds = builder.startingHandKinds;
        this.shareOfWeakerHands = builder.shareOfWeakerHands;
        this.handName = builder.handName;
    }

    /**
     * Returns the user's two hole cards, each as the rank symbol followed by
     * the suit symbol, for example "A♠" or "10♥".
     */
    public List<String> getHoleCards() {
        return this.holeCards;
    }

    /**
     * Returns the community cards, written the same way as the hole cards.
     */
    public List<String> getBoardCards() {
        return this.boardCards;
    }

    /**
     * Returns the opponent's two cards the chances were worked out against,
     * written the same way as the hole cards, or an empty list when the
     * opponent may hold any two unseen cards.
     */
    public List<String> getOpponentCards() {
        return this.opponentCards;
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

    /**
     * Returns where the hole cards rank among all kinds of starting hand:
     * 1 for the strongest.
     */
    public int getStartingHandRank() {
        return this.startingHandRank;
    }

    /**
     * Returns how many kinds of starting hand there are to rank against.
     */
    public int getStartingHandKinds() {
        return this.startingHandKinds;
    }

    /**
     * Returns the fraction of all possible pairs of hole cards that are weaker
     * starting hands than the user's, between 0 and 1.
     */
    public double getShareOfWeakerHands() {
        return this.shareOfWeakerHands;
    }

    /**
     * Returns the name of the best hand the hole cards and community cards
     * make, for example "Two Pair", or an empty text when there are no
     * community cards yet.
     */
    public String getHandName() {
        return this.handName;
    }

    /**
     * Makes a {@link CalculateEquityOutputData}. Lists start empty, texts
     * start empty, and numbers start at 0.
     */
    public static final class Builder {
        private List<String> holeCards = List.of();
        private List<String> boardCards = List.of();
        private List<String> opponentCards = List.of();
        private String street = "";
        private double win;
        private double tie;
        private double lose;
        private boolean exact;
        private int startingHandRank;
        private int startingHandKinds;
        private double shareOfWeakerHands;
        private String handName = "";

        /**
         * Sets the cards the chances are for.
         *
         * @param hole  the user's hole cards as text
         * @param board the community cards as text
         * @return this builder
         */
        public Builder setCards(List<String> hole, List<String> board) {
            this.holeCards = List.copyOf(hole);
            this.boardCards = List.copyOf(board);
            return this;
        }

        /**
         * Sets the opponent's cards the chances were worked out against.
         *
         * @param opponent the opponent's two cards as text, or an empty list
         * @return this builder
         */
        public Builder setOpponentCards(List<String> opponent) {
            this.opponentCards = List.copyOf(opponent);
            return this;
        }

        public Builder setStreet(String value) {
            this.street = value;
            return this;
        }

        /**
         * Sets the chances of winning, tying, and losing, each between 0 and 1.
         *
         * @return this builder
         */
        public Builder setChances(double winChance, double tieChance, double loseChance) {
            this.win = winChance;
            this.tie = tieChance;
            this.lose = loseChance;
            return this;
        }

        public Builder setExact(boolean value) {
            this.exact = value;
            return this;
        }

        /**
         * Sets how strong the hole cards are as a starting hand.
         *
         * @param rank        where they rank, 1 for the strongest
         * @param kinds       how many kinds of starting hand there are
         * @param weakerShare the fraction of all possible hole cards that are weaker
         * @return this builder
         */
        public Builder setStartingHand(int rank, int kinds, double weakerShare) {
            this.startingHandRank = rank;
            this.startingHandKinds = kinds;
            this.shareOfWeakerHands = weakerShare;
            return this;
        }

        public Builder setHandName(String value) {
            this.handName = value;
            return this;
        }

        /**
         * Makes the output.
         */
        public CalculateEquityOutputData build() {
            return new CalculateEquityOutputData(this);
        }
    }
}
