package view;

import java.util.List;
import java.util.Locale;

import interface_adapter.table.TableEventView;
import interface_adapter.table.TableState;

/**
 * The words the game screen sets over the table, apart from the sentences
 * the presenters already wrote: the labels beside the chips, the line at the
 * top, and how a hand or a match came out.
 */
final class TableWording {

    /** The label beside the human's stack. */
    static final String YOU = "YOU";

    /** The label beside the pot. */
    static final String POT = "POT";

    /** What follows the chance of winning. */
    static final String TO_WIN = "to win";

    /** What follows the sentence about a move of the opponent that the language model chose. */
    static final String BY_LANGUAGE_MODEL = "by the language model";

    private static final String HAND = "HAND ";
    private static final String BLINDS = "BLINDS ";
    private static final String BLIND_SEPARATOR = " / ";
    private static final String PERCENT_SIGN = "%";
    private static final String TIE = " tie";
    private static final String YOU_WIN = "You win";
    private static final String WINS = " wins";
    private static final String SPLIT_POT = "Split pot";
    private static final String YOU_TAKE = " — you take";
    private static final String YOU_FOLDED = "YOU FOLDED";
    private static final String FOLDED = " FOLDED";
    private static final String MATCH_WON = "The match is yours.";
    private static final String MATCH_LOST = "The house takes the match.";
    private static final String FULL_STOP = ".";
    private static final String JOIN = "  ·  ";
    private static final double WHOLE = 100.0;
    private static final int CERTAIN = 100;

    private TableWording() {
    }

    /**
     * Returns the number of the hand as the top line shows it, or an empty
     * text before the first hand.
     *
     * @param number the number of the hand, from 1
     * @return for example "HAND 12"
     */
    static String hand(int number) {
        String text = "";
        if (number > 0) {
            text = HAND + number;
        }
        return text;
    }

    /**
     * Returns the blinds as the top line shows them, or an empty text while
     * they are not known.
     *
     * @param small the small blind
     * @param big the big blind
     * @return for example "BLINDS 5 / 10"
     */
    static String blinds(int small, int big) {
        String text = "";
        if (big > 0) {
            text = BLINDS + small + BLIND_SEPARATOR + big;
        }
        return text;
    }

    /**
     * Returns a chance as a whole percentage. A chance that is not certain
     * is never shown as 100%, and one that is not lost never as 0%.
     *
     * @param chance the chance, from 0 to 1
     * @return for example "71%"
     */
    static String percent(double chance) {
        return percentNumber(chance) + PERCENT_SIGN;
    }

    /**
     * Returns a chance as a whole number of percent, rounded the way
     * {@link #percent} shows it.
     *
     * @param chance the chance, from 0 to 1
     * @return the number, from 0 to 100
     */
    static int percentNumber(double chance) {
        int percent = (int) Math.round(chance * WHOLE);
        if (percent == CERTAIN && chance < 1.0) {
            percent = CERTAIN - 1;
        }
        else if (percent == 0 && chance > 0.0) {
            percent = 1;
        }
        return percent;
    }

    /**
     * Returns the chance of a tie in a few words.
     *
     * @param chance the chance, from 0 to 1
     * @return for example "3% tie"
     */
    static String tie(double chance) {
        return percent(chance) + TIE;
    }

    /**
     * Returns a sentence of an event as a caption: with its full stop.
     *
     * @param event the event
     * @return the sentence
     */
    static String sentence(TableEventView event) {
        return event.getText() + FULL_STOP;
    }

    /**
     * Returns the sentence about the opponent's move with a quiet mark after
     * it if the language model chose that move. A move of the built-in
     * opponent carries no mark: most players have no language model, and
     * every move would otherwise carry the same words.
     *
     * @param line the sentence about the move, or an empty text
     * @param state the state that reports the move
     * @return for example "Opponent raises to 60.  ·  by the language
     *         model"; the line as it is if the state does not say that the
     *         language model decided, or if there is no sentence to mark
     */
    static String attributed(String line, TableState state) {
        String attributed = line;
        if (!line.isEmpty() && TableState.DECIDED_BY_LLM.equals(state.getDecidedBy())) {
            attributed = join(line, BY_LANGUAGE_MODEL);
        }
        return attributed;
    }

    /**
     * Returns who won a finished hand and how much, in a few words.
     *
     * @param state the state of the finished hand
     * @param events the events that ended it, which hold the amount
     * @return "You win 240", "Opponent wins 240", or "Split pot — you take
     *         120"; without the event that paid the pot, the same words
     *         without the amount
     */
    static String result(TableState state, List<TableEventView> events) {
        String result = SPLIT_POT;
        if (TableState.HUMAN.equals(state.getWinner())) {
            result = YOU_WIN + amountPaid(events, TableEventView.WIN, TableState.HUMAN);
        }
        else if (TableState.OPPONENT.equals(state.getWinner())) {
            result = state.getOpponentName() + WINS + amountPaid(events, TableEventView.WIN, TableState.OPPONENT);
        }
        else {
            String share = amountPaid(events, TableEventView.SPLIT, TableState.HUMAN);
            if (!share.isEmpty()) {
                result = SPLIT_POT + YOU_TAKE + share;
            }
        }
        return result;
    }

    /**
     * Returns what decided a finished hand, in capitals: the name of the
     * winning hand, or who folded.
     *
     * @param state the state of the finished hand
     * @return for example "FULL HOUSE" or "OPPONENT FOLDED"; empty if the
     *         state names no hand
     */
    static String reason(TableState state) {
        String reason = state.getHumanHandName();
        if (TablePicture.endedWithAFold(state) && TableState.HUMAN.equals(state.getWinner())) {
            reason = state.getOpponentName() + FOLDED;
        }
        else if (TablePicture.endedWithAFold(state)) {
            reason = YOU_FOLDED;
        }
        else if (TableState.OPPONENT.equals(state.getWinner())) {
            reason = state.getOpponentHandName();
        }
        return capitals(reason);
    }

    /**
     * Returns how the match came out for the human.
     *
     * @param state the state of a match that is over
     * @return "The match is yours." or "The house takes the match."
     */
    static String match(TableState state) {
        String line = MATCH_LOST;
        if (state.getHumanChips() > state.getOpponentChips()) {
            line = MATCH_WON;
        }
        return line;
    }

    /**
     * Joins two labels into one line, leaving out an empty one.
     *
     * @param first the first label
     * @param second the second label
     * @return the line
     */
    static String join(String first, String second) {
        String line = first + JOIN + second;
        if (first.isEmpty() || second.isEmpty()) {
            line = first + second;
        }
        return line;
    }

    /**
     * Returns a text in capitals, as labels are set.
     *
     * @param text the text
     * @return the text in capitals
     */
    static String capitals(String text) {
        return text.toUpperCase(Locale.ROOT);
    }

    /**
     * Returns the amount the pot paid a player, with a space before it, or
     * nothing if no event says. The type is {@link TableEventView#WIN} for
     * the whole pot and {@link TableEventView#SPLIT} for a share of it.
     */
    private static String amountPaid(List<TableEventView> events, String type, String actor) {
        String amount = "";
        for (TableEventView event : events) {
            if (type.equals(event.getType()) && actor.equals(event.getActor())) {
                amount = " " + event.getAmount();
            }
        }
        return amount;
    }
}
