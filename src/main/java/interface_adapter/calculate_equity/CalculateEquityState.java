package interface_adapter.calculate_equity;

import java.util.List;

/**
 * Everything the chance-of-winning screen shows, at one moment: either the
 * chances for the cards last entered, or why those cards could not be used,
 * or nothing yet. The presenter has already turned every number into the
 * words and percentages the screen shows.
 *
 * <p>A state cannot be changed. A new one is made with a {@link Builder}.
 */
public final class CalculateEquityState {
    private final boolean hasResult;
    private final List<String> holeCards;
    private final List<String> opponentCards;
    private final List<String> boardCards;
    private final String cards;
    private final String situation;
    private final String startingHand;
    private final String handName;
    private final double win;
    private final double tie;
    private final double lose;
    private final String winText;
    private final String tieText;
    private final String loseText;
    private final String equityText;
    private final String method;
    private final String errorMessage;

    private CalculateEquityState(Builder builder) {
        this.hasResult = builder.hasResult;
        this.holeCards = builder.holeCards;
        this.opponentCards = builder.opponentCards;
        this.boardCards = builder.boardCards;
        this.cards = builder.cards;
        this.situation = builder.situation;
        this.startingHand = builder.startingHand;
        this.handName = builder.handName;
        this.win = builder.win;
        this.tie = builder.tie;
        this.lose = builder.lose;
        this.winText = builder.winText;
        this.tieText = builder.tieText;
        this.loseText = builder.loseText;
        this.equityText = builder.equityText;
        this.method = builder.method;
        this.errorMessage = builder.errorMessage;
    }

    /**
     * Returns the state of a screen on which nothing has been worked out yet.
     */
    public static CalculateEquityState empty() {
        return new Builder().build();
    }

    /**
     * Returns true if the state holds chances to show.
     */
    public boolean hasResult() {
        return this.hasResult;
    }

    /**
     * Returns the user's hole cards the chances are for, each as text such as
     * "A♠", in a list that cannot be changed; empty when there is no result.
     */
    public List<String> getHoleCards() {
        return this.holeCards;
    }

    /**
     * Returns the opponent's cards the chances are against, or an empty list
     * when the opponent may hold any two cards or there is no result.
     */
    public List<String> getOpponentCards() {
        return this.opponentCards;
    }

    /**
     * Returns the community cards the chances are for, from none to five.
     */
    public List<String> getBoardCards() {
        return this.boardCards;
    }

    /** 
     * Returns the cards the chances are for, for example "A♠ K♠ | Q♠ J♠ 10♠". 
     */
    public String getCards() {
        return this.cards;
    }

    /**
     * Returns the betting round the cards describe, for example "On the flop".
     */
    public String getSituation() {
        return this.situation;
    }

    /**
     * Returns how strong the hole cards are as a starting hand, as a sentence,
     * or an empty text once there are community cards.
     */
    public String getStartingHand() {
        return this.startingHand;
    }

    /**
     * Returns the hand the cards make, for example "Your hand: Two Pair", or an
     * empty text before the flop.
     */
    public String getHandName() {
        return this.handName;
    }

    /**
     * Returns the chance of winning, between 0 and 1.
     */
    public double getWin() {
        return this.win;
    }

    /**
     * Returns the chance of tying, between 0 and 1.
     */
    public double getTie() {
        return this.tie;
    }

    /**
     * Returns the chance of losing, between 0 and 1.
     */
    public double getLose() {
        return this.lose;
    }

    /**
     * Returns the chance of winning as a percentage, for example "62.3%".
     */
    public String getWinText() {
        return this.winText;
    }

    /**
     * Returns the chance of tying as a percentage.
     */
    public String getTieText() {
        return this.tieText;
    }

    /**
     * Returns the chance of losing as a percentage.
     */
    public String getLoseText() {
        return this.loseText;
    }

    /**
     * Returns the share of the pot the user can expect, as a percentage.
     */
    public String getEquityText() {
        return this.equityText;
    }

    /**
     * Returns how the chances were worked out, as a sentence.
     */
    public String getMethod() {
        return this.method;
    }

    /**
     * Returns why the cards could not be used, or an empty text if they could.
     */
    public String getErrorMessage() {
        return this.errorMessage;
    }

    /**
     * Makes a {@link CalculateEquityState}. Every text starts empty, every
     * chance starts at 0, and there is no result until one is set.
     */
    public static final class Builder {
        private boolean hasResult;
        private List<String> holeCards = List.of();
        private List<String> opponentCards = List.of();
        private List<String> boardCards = List.of();
        private String cards = "";
        private String situation = "";
        private String startingHand = "";
        private String handName = "";
        private double win;
        private double tie;
        private double lose;
        private String winText = "";
        private String tieText = "";
        private String loseText = "";
        private String equityText = "";
        private String method = "";
        private String errorMessage = "";

        /**
         * Sets the chances to show, as numbers between 0 and 1 and as
         * percentages, and marks the state as holding a result.
         *
         * @return this builder
         */
        public Builder setChances(double winChance, String winPercent, double tieChance,
                                  String tiePercent, double loseChance, String losePercent) {
            this.hasResult = true;
            this.win = winChance;
            this.winText = winPercent;
            this.tie = tieChance;
            this.tieText = tiePercent;
            this.lose = loseChance;
            this.loseText = losePercent;
            return this;
        }

        /**
         * Sets each group of cards the chances are for, for the screen to draw.
         *
         * @param hole the user's hole cards as text
         * @param opponent the opponent's cards as text, or an empty list
         * @param board the community cards as text
         * @return this builder
         */
        public Builder setCardLists(List<String> hole, List<String> opponent, List<String> board) {
            this.holeCards = List.copyOf(hole);
            this.opponentCards = List.copyOf(opponent);
            this.boardCards = List.copyOf(board);
            return this;
        }

        public Builder setCards(String value) {
            this.cards = value;
            return this;
        }

        public Builder setSituation(String value) {
            this.situation = value;
            return this;
        }

        public Builder setStartingHand(String value) {
            this.startingHand = value;
            return this;
        }

        public Builder setHandName(String value) {
            this.handName = value;
            return this;
        }

        public Builder setEquityText(String value) {
            this.equityText = value;
            return this;
        }

        public Builder setMethod(String value) {
            this.method = value;
            return this;
        }

        public Builder setErrorMessage(String value) {
            this.errorMessage = value;
            return this;
        }

        /**
         * Makes the state.
         */
        public CalculateEquityState build() {
            return new CalculateEquityState(this);
        }
    }
}
