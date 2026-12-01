package use_case.calculate_equity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import entity.Card;
import entity.EquityCalculator;
import entity.EquityResult;
import entity.Rank;
import entity.Street;
import entity.Suit;

/**
 * Runs the use case "Calculate the chance of winning": turns the cards the
 * user entered into cards, checks that they describe a situation that can
 * happen in a hand, and works out the chances of winning, tying, and losing
 * against one opponent holding any two of the other cards.
 *
 * <p>Only the cards the user entered are used. The chances come from
 * {@link EquityCalculator}, the same calculation the game table uses, so they
 * are exact once there are community cards and read from a table worked out
 * ahead of time before the flop.
 */
public class CalculateEquityInteractor implements CalculateEquityInputBoundary {
    private static final int HOLE_SIZE = 2;
    private static final int FLOP_SIZE = 3;
    private static final int TURN_SIZE = 4;
    private static final int RIVER_SIZE = 5;
    private static final String TEN_LETTER = "T";

    private static final String NOT_A_CARD =
            "\"%s\" is not a card. Write a rank (2-10, J, Q, K, A) and a suit, for example A♠ or 10h.";
    private static final String WRONG_HOLE_COUNT = "Enter exactly two hole cards (you entered %d).";
    private static final String WRONG_BOARD_COUNT =
            "Enter 0, 3, 4, or 5 community cards: none before the flop, then 3, 4, and 5 "
                    + "after the flop, turn, and river (you entered %d).";
    private static final String DUPLICATE = "%s was entered more than once. Each card can be used only once.";

    private final CalculateEquityOutputBoundary outputBoundary;
    private final EquityCalculator calculator;

    /**
     * Creates the interactor.
     *
     * @param outputBoundary where the result is reported
     * @throws IllegalArgumentException if outputBoundary is null
     */
    public CalculateEquityInteractor(CalculateEquityOutputBoundary outputBoundary) {
        this(outputBoundary, new EquityCalculator());
    }

    /**
     * Creates the interactor with the calculator supplied by the caller.
     *
     * @param outputBoundary where the result is reported
     * @param calculator works out the chances
     * @throws IllegalArgumentException if an argument is null
     */
    public CalculateEquityInteractor(CalculateEquityOutputBoundary outputBoundary, EquityCalculator calculator) {
        if (outputBoundary == null || calculator == null) {
            throw new IllegalArgumentException("outputBoundary and calculator must not be null");
        }
        this.outputBoundary = outputBoundary;
        this.calculator = calculator;
    }

    @Override
    public void execute(CalculateEquityInputData inputData) {
        List<Card> holeCards = new ArrayList<>();
        List<Card> boardCards = new ArrayList<>();
        String problem = parseAll(inputData.getHoleCards(), holeCards);
        if (problem == null) {
            problem = parseAll(inputData.getBoardCards(), boardCards);
        }
        if (problem == null) {
            problem = checkCounts(holeCards.size(), boardCards.size());
        }
        if (problem == null) {
            problem = findRepeatedCard(holeCards, boardCards);
        }

        if (problem != null) {
            this.outputBoundary.prepareFailView(problem);
        }
        else {
            EquityResult chances = this.calculator.calculate(holeCards, boardCards);
            this.outputBoundary.prepareSuccessView(new CalculateEquityOutputData(
                    textsOf(holeCards), textsOf(boardCards), streetOf(boardCards.size()).name(),
                    chances.getWin(), chances.getTie(), chances.getLose(), !boardCards.isEmpty()));
        }
    }

    /**
     * Turns each text into a card and adds it to the cards.
     *
     * @return null if every text is a card, otherwise why not
     */
    private static String parseAll(List<String> texts, List<Card> cards) {
        for (String text : texts) {
            Card card = parse(text);
            if (card == null) {
                return String.format(NOT_A_CARD, text.trim());
            }
            cards.add(card);
        }
        return null;
    }

    /**
     * Turns the text of one card into a card. The rank is "2" to "10", "T"
     * for ten, "J", "Q", "K", or "A"; the suit is a suit symbol or one of the
     * letters "s", "h", "d", and "c". Case and surrounding spaces do not
     * matter.
     *
     * @return the card, or null if the text is not a card
     */
    private static Card parse(String text) {
        String trimmed = text.trim();
        if (trimmed.length() < 2) {
            return null;
        }
        int last = trimmed.length() - 1;
        Rank rank = rankOf(trimmed.substring(0, last).toUpperCase(Locale.ROOT));
        Suit suit = suitOf(Character.toLowerCase(trimmed.charAt(last)));
        if (rank == null || suit == null) {
            return null;
        }
        return new Card(rank, suit);
    }

    private static Rank rankOf(String text) {
        if (TEN_LETTER.equals(text)) {
            return Rank.TEN;
        }
        for (Rank rank : Rank.values()) {
            if (rank.getSymbol().equals(text)) {
                return rank;
            }
        }
        return null;
    }

    private static Suit suitOf(char symbol) {
        for (Suit suit : Suit.values()) {
            if (suit.getSymbol().charAt(0) == symbol) {
                return suit;
            }
        }
        switch (symbol) {
            case 's':
                return Suit.SPADE;
            case 'h':
                return Suit.HEART;
            case 'd':
                return Suit.DIAMOND;
            case 'c':
                return Suit.CLUB;
            default:
                return null;
        }
    }

    /**
     * Checks that there are two hole cards and as many community cards as a
     * hand can show.
     *
     * @return null if the numbers are right, otherwise why not
     */
    private static String checkCounts(int holeCount, int boardCount) {
        if (holeCount != HOLE_SIZE) {
            return String.format(WRONG_HOLE_COUNT, holeCount);
        }
        boolean possible = boardCount == 0 || boardCount == FLOP_SIZE
                || boardCount == TURN_SIZE || boardCount == RIVER_SIZE;
        if (!possible) {
            return String.format(WRONG_BOARD_COUNT, boardCount);
        }
        return null;
    }

    /**
     * Finds the first card that appears twice among all the cards.
     *
     * @return null if every card is different, otherwise which card is repeated
     */
    private static String findRepeatedCard(List<Card> holeCards, List<Card> boardCards) {
        List<Card> all = new ArrayList<>(holeCards);
        all.addAll(boardCards);
        Set<Card> seen = new HashSet<>();
        for (Card card : all) {
            if (!seen.add(card)) {
                return String.format(DUPLICATE, card);
            }
        }
        return null;
    }

    private static Street streetOf(int boardCount) {
        switch (boardCount) {
            case FLOP_SIZE:
                return Street.FLOP;
            case TURN_SIZE:
                return Street.TURN;
            case RIVER_SIZE:
                return Street.RIVER;
            default:
                return Street.PREFLOP;
        }
    }

    private static List<String> textsOf(List<Card> cards) {
        List<String> texts = new ArrayList<>();
        for (Card card : cards) {
            texts.add(card.toString());
        }
        return texts;
    }
}
