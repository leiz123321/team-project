package interface_adapter.view_history;

import java.util.List;

/**
 * One past hand in full, ready to be shown: the players with their hole
 * cards, the community cards, the story of the hand street by street, and
 * the outcome.
 */
public final class HandDetailView {
    private final String id;
    private final String playedAtText;
    private final List<HandPlayerView> players;
    private final List<String> boardCards;
    private final List<String> boardCardIds;
    private final List<HandStreetView> streets;
    private final String winnerName;
    private final String outcomeText;

    /**
     * Creates the details of a hand. The community cards are given as text
     * and as picture ids; the presenter keeps the two forms in step.
     *
     * @param id the id of the hand
     * @param playedAtText when the hand was played, as the screen shows it
     * @param players the players, the small blind first
     * @param boardCards the community cards that were revealed, as text
     * @param boardCardIds the picture ids of those community cards
     * @param streets the streets of the hand, in the order they were played
     * @param winnerName the winner's name, or an empty text if the pot was
     *        split
     * @param outcomeText a sentence about how the hand ended for the human
     * @throws IllegalArgumentException if an argument is null
     * @throws NullPointerException if a list contains null
     */
    public HandDetailView(String id, String playedAtText, List<HandPlayerView> players, List<String> boardCards,
                          List<String> boardCardIds, List<HandStreetView> streets, String winnerName,
                          String outcomeText) {
        if (id == null || playedAtText == null || winnerName == null || outcomeText == null) {
            throw new IllegalArgumentException("texts must not be null");
        }
        if (players == null || boardCards == null || boardCardIds == null || streets == null) {
            throw new IllegalArgumentException("lists must not be null");
        }
        this.id = id;
        this.playedAtText = playedAtText;
        this.players = List.copyOf(players);
        this.boardCards = List.copyOf(boardCards);
        this.boardCardIds = List.copyOf(boardCardIds);
        this.streets = List.copyOf(streets);
        this.winnerName = winnerName;
        this.outcomeText = outcomeText;
    }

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
     * Returns the players of the hand, as a list that cannot be changed. The
     * player who posted the small blind, and so held the dealer button, comes
     * first.
     */
    public List<HandPlayerView> getPlayers() {
        return this.players;
    }

    /**
     * Returns the community cards that were revealed, as text such as "A♠",
     * as a list that cannot be changed.
     */
    public List<String> getBoardCards() {
        return this.boardCards;
    }

    /**
     * Returns the picture ids of the community cards that were revealed, such
     * as "AS", as a list that cannot be changed.
     */
    public List<String> getBoardCardIds() {
        return this.boardCardIds;
    }

    /**
     * Returns the story of the hand, as a list that cannot be changed: one
     * entry per street that was reached, in the order they were played, each
     * with its community cards and what happened on it.
     */
    public List<HandStreetView> getStreets() {
        return this.streets;
    }

    /**
     * Returns the name of the player who won the whole pot, or an empty text
     * if the pot was split.
     */
    public String getWinnerName() {
        return this.winnerName;
    }

    /**
     * Returns a sentence, with its full stop, about how the hand ended for
     * the human player: how many chips they won or lost, or that the pot was
     * split. It reads like "You won 120 chips" or "The pot was split".
     */
    public String getOutcomeText() {
        return this.outcomeText;
    }
}
