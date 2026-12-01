package interface_adapter.view_history;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import use_case.view_history.HandDetailData;

/**
 * Turns the action log of a past hand into its story, street by street. Each
 * line of the log names its street and says what happened in a few terse
 * words, such as "FLOP: Opponent RAISE 60"; here the lines are sorted by
 * street and each becomes a sentence in the voice of the game screen, such
 * as "Opponent raises to 60".
 *
 * <p>A player named "You" is addressed as "you"; every other player goes by
 * their name. A line that is not in one of the known forms is kept as it is.
 */
final class HandLogNarrator {
    private static final String YOU = "You";
    private static final String SMALL_BLIND = "small";
    private static final String BIG_BLIND = "big";
    private static final String RAISE = "RAISE";

    private static final int FLOP_END = 3;
    private static final int TURN_END = 4;
    private static final int RIVER_END = 5;

    private static final int FIRST = 1;
    private static final int SECOND = 2;
    private static final int THIRD = 3;

    /** A line of the log: the street in capitals, a colon, and what happened. */
    private static final Pattern LINE = Pattern.compile("([A-Z]+): (.*)");
    private static final Pattern BLIND = Pattern.compile("(.+) posts blind (\\d+)");
    private static final Pattern WIN = Pattern.compile("(.+) wins (\\d+)");
    private static final Pattern WAGER = Pattern.compile("(.+) (BET|RAISE) (\\d+)");
    private static final Pattern MOVE = Pattern.compile("(.+) (FOLD|CHECK|CALL)");
    private static final Pattern SPLIT = Pattern.compile("split pot (\\d+)");

    private HandLogNarrator() {
    }

    /**
     * Tells the story of a hand street by street. There is an entry for the
     * street before the flop, for every street whose community cards were
     * revealed (even if nobody could act on it any more), and for every other
     * street the log mentions, in the order they were played.
     *
     * @param hand the hand as the use case reported it
     * @return the streets of the hand, each with its community cards and its
     *         sentences
     */
    static List<HandStreetView> streetsOf(HandDetailData hand) {
        List<String> board = hand.getBoardCards();
        Map<String, List<String>> linesByStreet = new LinkedHashMap<>();
        linesByStreet.put(HandStreetView.PREFLOP, new ArrayList<>());
        if (board.size() >= FLOP_END) {
            linesByStreet.put(HandStreetView.FLOP, new ArrayList<>());
        }
        if (board.size() >= TURN_END) {
            linesByStreet.put(HandStreetView.TURN, new ArrayList<>());
        }
        if (board.size() >= RIVER_END) {
            linesByStreet.put(HandStreetView.RIVER, new ArrayList<>());
        }

        String street = HandStreetView.PREFLOP;
        for (String action : hand.getActions()) {
            String event = action;
            Matcher line = LINE.matcher(action);
            if (line.matches()) {
                street = line.group(FIRST);
                event = line.group(SECOND);
            }
            linesByStreet.computeIfAbsent(street, missing -> new ArrayList<>())
                    .add(sentenceOf(event, hand.getPlayerNames()));
        }

        List<HandStreetView> streets = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : linesByStreet.entrySet()) {
            List<String> cards = cardsOf(entry.getKey(), board);
            streets.add(new HandStreetView(entry.getKey(), HistoryFormat.headingOf(entry.getKey()), cards,
                    HistoryFormat.cardIds(cards), entry.getValue()));
        }
        return streets;
    }

    /**
     * Returns the community cards that were revealed on a street: the first
     * three on the flop, the fourth on the turn, and the fifth on the river.
     */
    private static List<String> cardsOf(String street, List<String> board) {
        int from = 0;
        int to = 0;
        if (HandStreetView.FLOP.equals(street)) {
            to = FLOP_END;
        }
        else if (HandStreetView.TURN.equals(street)) {
            from = FLOP_END;
            to = TURN_END;
        }
        else if (HandStreetView.RIVER.equals(street)) {
            from = TURN_END;
            to = RIVER_END;
        }
        List<String> cards = List.of();
        if (board.size() >= to) {
            cards = board.subList(from, to);
        }
        return cards;
    }

    /**
     * Puts one event of the log into a sentence without a full stop.
     *
     * @param event the line of the log without its street
     * @param playerNames the players of the hand, the small blind first
     */
    private static String sentenceOf(String event, List<String> playerNames) {
        Matcher blind = BLIND.matcher(event);
        Matcher win = WIN.matcher(event);
        Matcher wager = WAGER.matcher(event);
        Matcher move = MOVE.matcher(event);
        Matcher split = SPLIT.matcher(event);
        String sentence = event;
        if (blind.matches()) {
            String name = blind.group(FIRST);
            String which = BIG_BLIND;
            if (!playerNames.isEmpty() && playerNames.get(0).equals(name)) {
                which = SMALL_BLIND;
            }
            sentence = name + verb(name, "post") + " the " + which + " blind of " + blind.group(SECOND);
        }
        else if (win.matches()) {
            String name = win.group(FIRST);
            sentence = name + verb(name, "win") + " the pot of " + win.group(SECOND);
        }
        else if (wager.matches() && RAISE.equals(wager.group(SECOND))) {
            String name = wager.group(FIRST);
            sentence = name + verb(name, "raise") + " to " + wager.group(THIRD);
        }
        else if (wager.matches()) {
            String name = wager.group(FIRST);
            sentence = name + verb(name, "bet") + " " + wager.group(THIRD);
        }
        else if (move.matches()) {
            String name = move.group(FIRST);
            sentence = name + verb(name, move.group(SECOND).toLowerCase(Locale.ROOT));
        }
        else if (split.matches()) {
            sentence = "The pot of " + split.group(FIRST) + " is split";
        }
        return sentence;
    }

    /**
     * Returns a verb, with a space before it, in the form that goes with its
     * subject: as it is after "You", and with an "s" after a name.
     */
    private static String verb(String subject, String verb) {
        String form = " " + verb + "s";
        if (YOU.equals(subject)) {
            form = " " + verb;
        }
        return form;
    }
}
