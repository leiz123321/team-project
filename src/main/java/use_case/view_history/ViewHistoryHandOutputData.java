package use_case.view_history;

import java.util.List;

/**
 * The output of the use case "Review past hands" when one hand is shown: both
 * players' hole cards, the community cards, every action in order, and the
 * outcome. Cards are text such as "A♠".
 */
public final class ViewHistoryHandOutputData {
    private final HandSummary summary;
    private final String humanCards;
    private final String opponentName;
    private final String opponentCards;
    private final List<String> boardCards;
    private final List<String> actions;
    private final String winnerName;

    /**
     * Creates the output.
     *
     * @param summary the same summary the list shows for this hand
     * @param humanCards the human player's two hole cards, for example "A♠ K♥"
     * @param opponentName the computer opponent's name
     * @param opponentCards the opponent's two hole cards
     * @param boardCards the community cards that were revealed
     * @param actions everything that happened in the hand, in order
     * @param winnerName the winner's name, or null if the pot was split
     */
    public ViewHistoryHandOutputData(HandSummary summary, String humanCards, String opponentName,
                                     String opponentCards, List<String> boardCards,
                                     List<String> actions,
                                     String winnerName) {
        this.summary = summary;
        this.humanCards = humanCards;
        this.opponentName = opponentName;
        this.opponentCards = opponentCards;
        this.boardCards = List.copyOf(boardCards);
        this.actions = List.copyOf(actions);
        this.winnerName = winnerName;
    }

    public HandSummary getSummary() {
        return this.summary;
    }

    public String getHumanCards() {
        return this.humanCards;
    }

    public String getOpponentName() {
        return this.opponentName;
    }

    public String getOpponentCards() {
        return this.opponentCards;
    }

    public List<String> getBoardCards() {
        return this.boardCards;
    }

    public List<String> getActions() {
        return this.actions;
    }

    /**
     * Returns the winner's name, or null if the pot was split.
     */
    public String getWinnerName() {
        return this.winnerName;
    }
}
