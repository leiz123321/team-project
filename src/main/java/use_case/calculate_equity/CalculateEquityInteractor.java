package use_case.calculate_equity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import entity.Card;
import entity.EquityCalculator;
import entity.EquityResult;
import entity.HandEvaluator;
import entity.PreflopEquityTable;
import entity.Rank;
import entity.Street;
import entity.Suit;

/**
 * Runs the use case "Calculate the chance of winning": turns the cards the
 * user entered into cards, checks that they describe a situation that can
 * happen in a hand, and works out the chances of winning, tying, and losing
 * against one opponent: either an opponent holding any two of the other
 * cards, or one holding two cards the user chose. It also reports how
 * strong the hole cards are as a starting hand and, once there are community
 * cards, the name of the hand they make.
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
            "\"%s\" is not a card. Write a rank (2-10, J, Q, K, A) and a suit, " +
                    "for example A♠ or 10h.";
    private static final String WRONG_HOLE_COUNT = "Enter exactly two hole cards (you entered %d).";
    private static final String WRONG_BOARD_COUNT =
            "Enter 0, 3, 4, or 5 community cards: none before the flop, then 3, 4, and 5 "
                    + "after the flop, turn, and river (you entered %d).";
    private static final String WRONG_OPPONENT_COUNT = "Enter both of the opponent's cards, " +
            "or leave them empty to play against any two cards (you entered %d).";
    private static final String DUPLICATE = "%s was entered more than once. " +
            "Each card can be used only once.";

    private final CalculateEquityOutputBoundary outputBoundary;
    private final EquityCalculator calculator;
    private final PreflopEquityTable preflopTable = new PreflopEquityTable();
    private final HandEvaluator evaluator = new HandEvaluator();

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
     * @param calculator     works out the chances
     * @throws IllegalArgumentException if an argument is null
     */
    public CalculateEquityInteractor(CalculateEquityOutputBoundary outputBoundary,
                                     EquityCalculator calculator) {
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
        List<Card> opponentCards = new ArrayList<>();
        String problem = parseAll(inputData.getHoleCards(), holeCards);
        if (problem == null) {
            problem = parseAll(inputData.getBoardCards(), boardCards);
        }
        if (problem == null) {
            problem = parseAll(inputData.getOpponentCards(), opponentCards);
        }
        if (problem == null) {
            problem = checkCounts(holeCards.size(), boardCards.size(), opponentCards.size());
        }
        if (problem == null) {
            problem = findRepeatedCard(holeCards, boardCards, opponentCards);
        }

        if (problem != null) {
            this.outputBoundary.prepareFailView(problem);
        } else {
            this.outputBoundary.prepareSuccessView(describe(holeCards, boardCards, opponentCards));
        }
    }

    /**
     * Works out everything the user is shown about cards that have passed
     * every check: the chances, how strong the hole cards are as a starting
     * hand, and the hand the cards make once there are community cards.
     * With the opponent's cards known, every outcome can be counted even
     * before the flop, so the chances are always exact.
     */
    private CalculateEquityOutputData describe(List<Card> holeCards, List<Card> boardCards,
                                               List<Card> opponentCards) {
        EquityResult chances;
        if (opponentCards.isEmpty()) {
            chances = this.calculator.calculate(holeCards, boardCards);
        } else {
            chances = this.calculator.calculateAgainst(holeCards, opponentCards, boardCards);
        }
        Card first = holeCards.get(0);
        Card second = holeCards.get(1);
        String handName = "";
        if (!boardCards.isEmpty()) {
            List<Card> all = new ArrayList<>(holeCards);
            all.addAll(boardCards);
            handName = this.evaluator.evaluate(all).getCategory().getDisplayName();
        }
        return new CalculateEquityOutputData.Builder()
                .setCards(textsOf(holeCards), textsOf(boardCards))
                .setOpponentCards(textsOf(opponentCards))
                .setStreet(streetOf(boardCards.size()).name())
                .setChances(chances.getWin(), chances.getTie(), chances.getLose())
                .setExact(!boardCards.isEmpty() || !opponentCards.isEmpty())
                .setStartingHand(this.preflopTable.rank(first, second), PreflopEquityTable.KINDS,
                        this.preflopTable.shareOfWeakerHands(first, second))
                .setHandName(handName)
                .build();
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
     * Checks that there are two hole cards, as many community cards as a hand
     * can show, and either both of the opponent's cards or none.
     *
     * @return null if the numbers are right, otherwise why not
     */
    private static String checkCounts(int holeCount, int boardCount, int opponentCount) {
        if (holeCount != HOLE_SIZE) {
            return String.format(WRONG_HOLE_COUNT, holeCount);
        }
        boolean possible = boardCount == 0 || boardCount == FLOP_SIZE
                || boardCount == TURN_SIZE || boardCount == RIVER_SIZE;
        if (!possible) {
            return String.format(WRONG_BOARD_COUNT, boardCount);
        }
        if (opponentCount != 0 && opponentCount != HOLE_SIZE) {
            return String.format(WRONG_OPPONENT_COUNT, opponentCount);
        }
        return null;
    }

    /**
     * Finds the first card that appears twice among all the cards.
     *
     * @return null if every card is different, otherwise which card is repeated
     */
    private static String findRepeatedCard(List<Card> holeCards, List<Card> boardCards,
                                           List<Card> opponentCards) {
        List<Card> all = new ArrayList<>(holeCards);
        all.addAll(boardCards);
        all.addAll(opponentCards);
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
