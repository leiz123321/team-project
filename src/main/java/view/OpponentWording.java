package view;

import java.util.Locale;
import java.util.Map;

/**
 * The words the screens use for the computer opponent's settings: a phrase
 * for how aggressive it is and a line about each playing style.
 */
final class OpponentWording {
    private static final int MEASURED_FROM = 25;
    private static final int BOLD_FROM = 55;
    private static final int RECKLESS_FROM = 80;

    private static final String PATIENT = "patient";
    private static final String MEASURED = "measured";
    private static final String BOLD = "bold";
    private static final String RECKLESS = "reckless";

    private static final Map<String, String> DESCRIPTIONS = Map.of(
            "tight", "Plays few hands, bets the good ones, and hardly ever bluffs.",
            "aggressive", "Bets and raises often, and calls where others fold.",
            "balanced", "Plays by the book: defends, bets for value, bluffs in measure.",
            "random", "At random, whatever the aggression; never folds a free check.");

    private OpponentWording() {
    }

    /**
     * Returns a word for an aggression.
     *
     * @param percent the aggression, from 0 to 100
     * @return "patient", "measured", "bold", or "reckless"
     */
    static String phraseOf(int percent) {
        String phrase = PATIENT;
        if (percent >= RECKLESS_FROM) {
            phrase = RECKLESS;
        }
        else if (percent >= BOLD_FROM) {
            phrase = BOLD;
        }
        else if (percent >= MEASURED_FROM) {
            phrase = MEASURED;
        }
        return phrase;
    }

    /**
     * Returns one line about a playing style.
     *
     * @param styleName the name of the style, in any case
     * @return the line, or an empty text for a style this screen has no
     *         words for
     */
    static String describe(String styleName) {
        return DESCRIPTIONS.getOrDefault(styleName.toLowerCase(Locale.ROOT), "");
    }

    /**
     * Returns the opponent's settings in a few words, such as "Balanced,
     * measured".
     *
     * @param styleName the name of the style
     * @param percent the aggression, from 0 to 100
     * @return the summary, or an empty text if no style is known yet
     */
    static String summarise(String styleName, int percent) {
        String summary = "";
        if (!styleName.isEmpty()) {
            summary = styleName + ", " + phraseOf(percent);
        }
        return summary;
    }
}
