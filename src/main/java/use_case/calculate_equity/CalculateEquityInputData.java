package use_case.calculate_equity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The input of the use case "Calculate the chance of winning": the cards the
 * user entered, as text. A card is a rank followed by a suit, for example
 * "A♠", "10♥", "Td", or "kc"; the interactor decides whether each text is a
 * card.
 */
public final class CalculateEquityInputData {
    private final List<String> holeCards;
    private final List<String> boardCards;
    private final List<String> opponentCards;

    /**
     * Creates the input with no opponent cards, so the chances are against an
     * opponent holding any two of the unseen cards.
     *
     * @param holeCards  the user's hole cards; null is treated as no cards,
     *                   and a null card as an empty text
     * @param boardCards the community cards; null is treated as no cards, and
     *                   a null card as an empty text
     */
    public CalculateEquityInputData(List<String> holeCards, List<String> boardCards) {
        this(holeCards, boardCards, List.of());
    }

    /**
     * Creates the input.
     *
     * @param holeCards     the user's hole cards; null is treated as no cards,
     *                      and a null card as an empty text
     * @param boardCards    the community cards; null is treated as no cards, and
     *                      a null card as an empty text
     * @param opponentCards the opponent's hole cards to test against, or none
     *                      for an opponent holding any two unseen cards; null is treated as
     *                      no cards, and a null card as an empty text
     */
    public CalculateEquityInputData(List<String> holeCards,
                                    List<String> boardCards, List<String> opponentCards) {
        this.holeCards = copyOf(holeCards);
        this.boardCards = copyOf(boardCards);
        this.opponentCards = copyOf(opponentCards);
    }

    private static List<String> copyOf(List<String> texts) {
        List<String> copy = new ArrayList<>();
        if (texts != null) {
            for (String text : texts) {
                copy.add(Objects.requireNonNullElse(text, ""));
            }
        }
        return Collections.unmodifiableList(copy);
    }

    /**
     * Returns the hole cards as entered, in a list that cannot be changed.
     */
    public List<String> getHoleCards() {
        return this.holeCards;
    }

    /**
     * Returns the community cards as entered, in a list that cannot be changed.
     */
    public List<String> getBoardCards() {
        return this.boardCards;
    }

    /**
     * Returns the opponent's cards as entered, in a list that cannot be
     * changed; it is empty when the opponent may hold any two cards.
     */
    public List<String> getOpponentCards() {
        return this.opponentCards;
    }
}
