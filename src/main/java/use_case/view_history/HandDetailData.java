package use_case.view_history;

import java.util.ArrayList;
import java.util.List;

/**
 * One past hand in full: the players, their hole cards, the community cards,
 * every action in order, and the outcome. The lists about players are in the
 * same order: the small blind first, then the big blind.
 */
public final class HandDetailData {
    private final String id;
    private final String playedAt;
    private final List<String> playerNames;
    private final List<List<String>> holeCards;
    private final List<String> boardCards;
    private final List<String> actions;
    private final String winnerName;
    private final List<Integer> chipChanges;

    /**
     * Creates the details of a hand.
     *
     * @param id the identifier of the hand's record
     * @param playedAt when the hand was played, as an ISO-8601 instant such as
     *        "2026-11-13T02:15:30Z"
     * @param playerNames the players' names
     * @param holeCards each player's hole cards, as a list of card texts such
     *        as "A♠"
     * @param boardCards the community cards that were revealed, as text
     * @param actions the lines of the hand's action log, in order
     * @param winnerName the winner's name, or an empty text if the pot was
     *        split
     * @param chipChanges how many chips each player won (positive) or lost
     *        (negative)
     * @throws IllegalArgumentException if an argument is null
     * @throws NullPointerException if a list contains null
     */
    public HandDetailData(String id, String playedAt, List<String> playerNames,
                          List<List<String>> holeCards, List<String> boardCards, List<String> actions,
                          String winnerName, List<Integer> chipChanges) {
        if (id == null || playedAt == null || winnerName == null) {
            throw new IllegalArgumentException("id, playedAt, and winnerName must not be null");
        }
        if (playerNames == null || holeCards == null || boardCards == null || actions == null
                || chipChanges == null) {
            throw new IllegalArgumentException("lists must not be null");
        }
        this.id = id;
        this.playedAt = playedAt;
        this.playerNames = List.copyOf(playerNames);
        List<List<String>> holeCardCopies = new ArrayList<>();
        for (List<String> cards : holeCards) {
            holeCardCopies.add(List.copyOf(cards));
        }
        this.holeCards = List.copyOf(holeCardCopies);
        this.boardCards = List.copyOf(boardCards);
        this.actions = List.copyOf(actions);
        this.winnerName = winnerName;
        this.chipChanges = List.copyOf(chipChanges);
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
     * Returns the players' names, as a list that cannot be changed.
     */
    public List<String> getPlayerNames() {
        return this.playerNames;
    }

    /**
     * Returns each player's hole cards as a list of card texts. Neither the
     * outer list nor the inner lists can be changed.
     */
    public List<List<String>> getHoleCards() {
        return this.holeCards;
    }

    /**
     * Returns the community cards that were revealed, as text, as a list that
     * cannot be changed.
     */
    public List<String> getBoardCards() {
        return this.boardCards;
    }

    /**
     * Returns the lines of the hand's action log, in order, as a list that
     * cannot be changed.
     */
    public List<String> getActions() {
        return this.actions;
    }

    /**
     * Returns the winner's name, or an empty text if the pot was split.
     */
    public String getWinnerName() {
        return this.winnerName;
    }

    /**
     * Returns how many chips each player won (positive) or lost (negative),
     * as a list that cannot be changed.
     */
    public List<Integer> getChipChanges() {
        return this.chipChanges;
    }
}
