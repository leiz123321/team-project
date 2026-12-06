package interface_adapter.view_history;

import java.util.List;

/**
 * Everything the hand history screen shows at one moment: the list of hands,
 * the details of the selected hand if there is one, and a message such as
 * "No hands have been played yet." The presenter has already turned every
 * value into the text the screen shows.
 *
 * <p>A state cannot be changed. A new one is made with a {@link Builder}.
 */
public final class ViewHistoryState {
    private final List<String> handIds;
    private final List<String> rows;
    private final String selectedHandId;
    private final String title;
    private final String yourCards;
    private final String opponentCards;
    private final String boardCards;
    private final List<String> actions;
    private final String outcome;
    private final String message;

    private ViewHistoryState(Builder builder) {
        this.handIds = builder.handIds;
        this.rows = builder.rows;
        this.selectedHandId = builder.selectedHandId;
        this.title = builder.title;
        this.yourCards = builder.yourCards;
        this.opponentCards = builder.opponentCards;
        this.boardCards = builder.boardCards;
        this.actions = builder.actions;
        this.outcome = builder.outcome;
        this.message = builder.message;
    }

    /** Returns the state of a screen that has not loaded the history yet. */
    public static ViewHistoryState empty() {
        return new Builder().build();
    }

    /**
     * Returns the identifiers of the listed hands, in the same order as
     * {@link #getRows()}, so the screen can tell which hand a row is.
     */
    public List<String> getHandIds() {
        return this.handIds;
    }

    /** Returns one line of text per listed hand, newest first. */
    public List<String> getRows() {
        return this.rows;
    }

    /** Returns true if the details of a hand are shown. */
    public boolean hasSelection() {
        return !this.selectedHandId.isEmpty();
    }

    /** Returns the identifier of the hand whose details are shown, or an empty text. */
    public String getSelectedHandId() {
        return this.selectedHandId;
    }

    public String getTitle() {
        return this.title;
    }

    public String getYourCards() {
        return this.yourCards;
    }

    public String getOpponentCards() {
        return this.opponentCards;
    }

    public String getBoardCards() {
        return this.boardCards;
    }

    /** Returns every action of the selected hand, in order. */
    public List<String> getActions() {
        return this.actions;
    }

    public String getOutcome() {
        return this.outcome;
    }

    /** Returns a message for the user, or an empty text if there is none. */
    public String getMessage() {
        return this.message;
    }

    /**
     * Returns a builder that starts with this state's values, so a state can
     * be made that differs in only a few of them.
     */
    public Builder toBuilder() {
        Builder builder = new Builder()
                .setList(this.handIds, this.rows)
                .setDetails(this.selectedHandId, this.title, this.yourCards, this.opponentCards,
                        this.boardCards,
                        this.actions, this.outcome);
        return builder.setMessage(this.message);
    }

    /**
     * Makes a {@link ViewHistoryState}. Lists start empty and texts start
     * empty, which means no hand is listed or selected.
     */
    public static final class Builder {
        private List<String> handIds = List.of();
        private List<String> rows = List.of();
        private String selectedHandId = "";
        private String title = "";
        private String yourCards = "";
        private String opponentCards = "";
        private String boardCards = "";
        private List<String> actions = List.of();
        private String outcome = "";
        private String message = "";

        /**
         * Sets the listed hands.
         *
         * @param ids the hands' identifiers
         * @param texts one line of text per hand, in the same order
         * @return this builder
         * @throws IllegalArgumentException if the lists have different sizes
         */
        public Builder setList(List<String> ids, List<String> texts) {
            if (ids.size() != texts.size()) {
                throw new IllegalArgumentException(
                        "every listed hand needs one identifier and one row");
            }
            this.handIds = List.copyOf(ids);
            this.rows = List.copyOf(texts);
            return this;
        }

        /**
         * Sets the details of the selected hand.
         *
         * @return this builder
         */
        public Builder setDetails(String handId, String heading, String yours, String opponents,
                String board,
                                  List<String> actionLines, String result) {
            this.selectedHandId = handId;
            this.title = heading;
            this.yourCards = yours;
            this.opponentCards = opponents;
            this.boardCards = board;
            this.actions = List.copyOf(actionLines);
            this.outcome = result;
            return this;
        }

        /** Removes the details of the selected hand. */
        public Builder clearDetails() {
            return setDetails("", "", "", "", "", List.of(), "");
        }

        public Builder setMessage(String value) {
            this.message = value;
            return this;
        }

        /** Makes the state. */
        public ViewHistoryState build() {
            return new ViewHistoryState(this);
        }
    }
}
