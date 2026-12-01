package use_case.calculate_equity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The input of the use case "Calculate the chance of winning": the cards the
 * user entered, as text. A card is a rank followed by a suit, for example
 * "A♠", "10♥", "Td", or "kc"; the interactor decides whether each text is a
 * card.
 */
public final class CalculateEquityInputData {
    private final List<String> holeCards;
    private final List<String> boardCards;

    /**
     * Creates the input.
     *
     * @param holeCards the user's hole cards; null is treated as no cards,
     *        and a null card as an empty text
     * @param boardCards the community cards; null is treated as no cards, and
     *        a null card as an empty text
     */
    public CalculateEquityInputData(List<String> holeCards, List<String> boardCards) {
        this.holeCards = copyOf(holeCards);
        this.boardCards = copyOf(boardCards);
    }

    private static List<String> copyOf(List<String> texts) {
        List<String> copy = new ArrayList<>();
        if (texts != null) {
            for (String text : texts) {
                if (text == null) {
                    copy.add("");
                }
                else {
                    copy.add(text);
                }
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
}
