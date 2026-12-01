package interface_adapter.view_history;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import interface_adapter.table.CardIds;

/**
 * The small conversions that the history screen's presenter and the reader of
 * the action log share: chips with a sign, card text as picture ids, and a
 * word written in capitals as a heading.
 */
final class HistoryFormat {
    private static final String PLUS_SIGN = "+";

    /** The minus sign of print, U+2212, which is as wide as the plus sign. */
    private static final String MINUS_SIGN = "−";

    private HistoryFormat() {
    }

    /**
     * Writes a change in chips with its sign: "+120" for a gain, "−40" for a
     * loss, and "0" for no change.
     *
     * @param change how many chips were won (positive) or lost (negative)
     * @return the change as text
     */
    static String signedChips(int change) {
        String text = String.valueOf(change);
        if (change > 0) {
            text = PLUS_SIGN + change;
        }
        else if (change < 0) {
            text = MINUS_SIGN + Math.abs((long) change);
        }
        return text;
    }

    /**
     * Returns the picture ids of some cards, in the same order. The cards
     * come out of a file that may have been changed by hand, so a text that
     * is not a card does not stop the screen: it gets the id of a card lying
     * face down.
     *
     * @param cardTexts the cards as text, such as "A♠"
     * @return a new list of the ids, such as "AS"
     */
    static List<String> cardIds(List<String> cardTexts) {
        List<String> ids = new ArrayList<>();
        for (String cardText : cardTexts) {
            String id;
            try {
                id = CardIds.toId(cardText);
            }
            catch (IllegalArgumentException exception) {
                id = CardIds.BACK;
            }
            ids.add(id);
        }
        return ids;
    }

    /**
     * Writes a word that is all in capitals with only its first letter in
     * capitals: "PREFLOP" becomes "Preflop".
     *
     * @param capitals the word in capitals
     * @return the word as a heading
     */
    static String headingOf(String capitals) {
        String heading = capitals;
        if (!capitals.isEmpty()) {
            heading = capitals.substring(0, 1) + capitals.substring(1).toLowerCase(Locale.ROOT);
        }
        return heading;
    }
}
