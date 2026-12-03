package use_case.calculate_equity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import entity.Card;
import entity.Cards;
import entity.EquityCalculator;
import entity.EquityResult;

class CalculateEquityInteractorTest {
    private static final double EXACT = 1e-12;
    private static final String NOT_A_CARD_ENDING =
            "is not a card. Write a rank (2-10, J, Q, K, A) and a suit, for example A♠ or 10h.";

    private RecordingPresenter presenter;
    private RecordingCalculator calculator;
    private CalculateEquityInteractor interactor;

    @BeforeEach
    void setUp() {
        this.presenter = new RecordingPresenter();
        this.calculator = new RecordingCalculator();
        this.interactor = new CalculateEquityInteractor(this.presenter, this.calculator);
    }

    @Test
    void needsSomewhereToReportAndACalculator() {
        EquityCalculator real = new EquityCalculator();
        assertThrows(IllegalArgumentException.class, () -> new CalculateEquityInteractor(null));
        assertThrows(IllegalArgumentException.class, () -> new CalculateEquityInteractor(null, real));
        assertThrows(IllegalArgumentException.class, () -> new CalculateEquityInteractor(this.presenter, null));
    }

    @Test
    void readsTheChancesBeforeTheFlopFromTheTable() {
        CalculateEquityInteractor withRealCalculator = new CalculateEquityInteractor(this.presenter);

        withRealCalculator.execute(input("A♠ A♥", ""));

        assertEquals(List.of("success"), this.presenter.calls);
        CalculateEquityOutputData output = this.presenter.output;
        assertEquals(List.of("A♠", "A♥"), output.getHoleCards());
        assertEquals(List.of(), output.getBoardCards());
        assertEquals("PREFLOP", output.getStreet());
        assertFalse(output.isExact());
        // The table's entry for a pair of aces.
        assertEquals(0.8492, output.getWin(), EXACT);
        assertEquals(0.0055, output.getTie(), EXACT);
        assertEquals(1.0 - 0.8492 - 0.0055, output.getLose(), EXACT);
    }

    @Test
    void ranksTheStartingHandAmongAllKinds() {
        CalculateEquityInteractor withRealCalculator = new CalculateEquityInteractor(this.presenter);

        withRealCalculator.execute(input("A♠ A♥", ""));

        CalculateEquityOutputData output = this.presenter.output;
        assertEquals(1, output.getStartingHandRank());
        assertEquals(169, output.getStartingHandKinds());
        assertEquals(1320 / 1326.0, output.getShareOfWeakerHands(), EXACT);
        assertEquals("", output.getHandName(), "there is no hand to name before the flop");
    }

    @Test
    void namesTheHandTheCardsMakeOnceThereAreCommunityCards() {
        this.interactor.execute(input("A♠ A♥", "K♦ 7♣ 2♥"));
        assertEquals("Pair", this.presenter.output.getHandName());

        this.interactor.execute(input("A♠ A♥", "K♦ 7♣ A♦ 7♠"));
        assertEquals("Full House", this.presenter.output.getHandName());

        this.interactor.execute(input("A♠ K♠", "Q♠ J♠ 10♠ 2♥ 3♦"));
        assertEquals("Straight Flush", this.presenter.output.getHandName());
        // The starting hand is still ranked, for the presenter to use or not.
        assertEquals(8, this.presenter.output.getStartingHandRank());
    }

    @Test
    void countsEveryOutcomeOnTheTurnTheSameWayTheGameDoes() {
        CalculateEquityInteractor withRealCalculator = new CalculateEquityInteractor(this.presenter);

        withRealCalculator.execute(input("A♠ A♥", "K♦ 7♣ 2♥ 9♠"));

        EquityResult expected = new EquityCalculator().calculate(Cards.cards("A♠ A♥"), Cards.cards("K♦ 7♣ 2♥ 9♠"));
        CalculateEquityOutputData output = this.presenter.output;
        assertEquals("TURN", output.getStreet());
        assertTrue(output.isExact());
        assertEquals(expected.getWin(), output.getWin(), EXACT);
        assertEquals(expected.getTie(), output.getTie(), EXACT);
        assertEquals(expected.getLose(), output.getLose(), EXACT);
    }

    @Test
    void theStrongestPossibleHandOnTheRiverAlwaysWins() {
        CalculateEquityInteractor withRealCalculator = new CalculateEquityInteractor(this.presenter);

        withRealCalculator.execute(input("A♠ K♠", "Q♠ J♠ 10♠ 2♥ 3♦"));

        CalculateEquityOutputData output = this.presenter.output;
        assertEquals("RIVER", output.getStreet());
        assertEquals(1.0, output.getWin(), EXACT);
        assertEquals(0.0, output.getTie(), EXACT);
        assertEquals(0.0, output.getLose(), EXACT);
    }

    @Test
    void aRoyalFlushOnTheBoardIsAlwaysATie() {
        CalculateEquityInteractor withRealCalculator = new CalculateEquityInteractor(this.presenter);

        withRealCalculator.execute(input("2♥ 3♦", "A♠ K♠ Q♠ J♠ 10♠"));

        assertEquals(1.0, this.presenter.output.getTie(), EXACT);
        // Every hand splits the pot, so the user can expect half of it.
        assertEquals(0.5, this.presenter.output.getEquity(), EXACT);
    }

    @Test
    void passesExactlyTheEnteredCardsToTheCalculatorAndReportsItsAnswer() {
        this.interactor.execute(input("Q♣ J♣", "10♣ 9♦ 2♠"));

        assertEquals(Cards.cards("Q♣ J♣"), this.calculator.holeCards);
        assertEquals(Cards.cards("10♣ 9♦ 2♠"), this.calculator.boardCards);
        CalculateEquityOutputData output = this.presenter.output;
        assertEquals("FLOP", output.getStreet());
        assertTrue(output.isExact());
        assertEquals(0.5, output.getWin(), EXACT);
        assertEquals(0.1, output.getTie(), EXACT);
        assertEquals(0.4, output.getLose(), EXACT);
    }

    @Test
    void acceptsSuitLettersTheLetterTForTenAndAnyCase() {
        this.interactor.execute(input("as Kd", " Td 10h 2C "));

        assertEquals(List.of("A♠", "K♦"), this.presenter.output.getHoleCards());
        assertEquals(List.of("10♦", "10♥", "2♣"), this.presenter.output.getBoardCards());
    }

    @Test
    void saysWhichTextIsNotACard() {
        assertFailure(input("A♠ Xx", ""), "\"Xx\" " + NOT_A_CARD_ENDING);
        assertFailure(input("A♠ 11♠", ""), "\"11♠\" " + NOT_A_CARD_ENDING);
        assertFailure(input("A♠ Az", ""), "\"Az\" " + NOT_A_CARD_ENDING);
        assertFailure(input("A♠ A", ""), "\"A\" " + NOT_A_CARD_ENDING);
        assertFailure(input("A♠ K♠", "Q♠ J♠ 1x"), "\"1x\" " + NOT_A_CARD_ENDING);
        assertFailure(new CalculateEquityInputData(List.of("A♠", "  "), List.of()), "\"\" " + NOT_A_CARD_ENDING);
    }

    @Test
    void needsExactlyTwoHoleCards() {
        assertFailure(input("", ""), "Enter exactly two hole cards (you entered 0).");
        assertFailure(input("A♠", "K♠ Q♠ J♠"), "Enter exactly two hole cards (you entered 1).");
        assertFailure(input("A♠ K♠ Q♠", ""), "Enter exactly two hole cards (you entered 3).");
    }

    @Test
    void needsAsManyCommunityCardsAsAHandCanShow() {
        String message = "Enter 0, 3, 4, or 5 community cards: none before the flop, then 3, 4, and 5 "
                + "after the flop, turn, and river (you entered %d).";
        assertFailure(input("A♠ K♠", "Q♠"), String.format(message, 1));
        assertFailure(input("A♠ K♠", "Q♠ J♠"), String.format(message, 2));
        assertFailure(input("A♠ K♠", "Q♠ J♠ 10♠ 9♠ 8♠ 7♠"), String.format(message, 6));
    }

    @Test
    void saysWhichCardWasEnteredTwice() {
        String message = "%s was entered more than once. Each card can be used only once.";
        assertFailure(input("A♠ as", ""), String.format(message, "A♠"));
        assertFailure(input("A♠ K♠", "Q♥ K♠ 2♦"), String.format(message, "K♠"));
        assertFailure(input("A♠ K♠", "Q♥ 10♦ Td"), String.format(message, "10♦"));
    }

    @Test
    void reportsATextThatIsNotACardBeforeTheNumberOfCards() {
        assertFailure(input("A♠ ??", "Q♠"), "\"??\" " + NOT_A_CARD_ENDING);
    }

    @Test
    void reportsTheNumberOfCardsBeforeARepeatedCard() {
        assertFailure(input("A♠ A♠ A♠", ""), "Enter exactly two hole cards (you entered 3).");
    }

    @Test
    void worksOutTheChancesAgainstTheOpponentsCardsWhenTheyAreGiven() {
        this.interactor.execute(input("Q♣ J♣", "10♣ 9♦ 2♠", "as Kd"));

        assertEquals(Cards.cards("A♠ K♦"), this.calculator.opponentCards);
        assertEquals(Cards.cards("Q♣ J♣"), this.calculator.holeCards);
        assertEquals(Cards.cards("10♣ 9♦ 2♠"), this.calculator.boardCards);
        CalculateEquityOutputData output = this.presenter.output;
        assertEquals(List.of("A♠", "K♦"), output.getOpponentCards());
        assertEquals(0.3, output.getWin(), EXACT);
        assertEquals(0.2, output.getTie(), EXACT);
        assertEquals(0.5, output.getLose(), EXACT);
    }

    @Test
    void againstKnownCardsEvenTheChancesBeforeTheFlopAreExact() {
        this.interactor.execute(input("A♠ A♥", "", "K♠ K♥"));

        assertEquals("PREFLOP", this.presenter.output.getStreet());
        assertTrue(this.presenter.output.isExact());
    }

    @Test
    void withoutOpponentCardsTheOpponentMayHoldAnyTwo() {
        this.interactor.execute(input("A♠ A♥", "K♦ 7♣ 2♥"));

        assertNull(this.calculator.opponentCards, "the any-two-cards calculation is used");
        assertEquals(List.of(), this.presenter.output.getOpponentCards());
    }

    @Test
    void countsEveryRiverCardAgainstTheOpponentsCards() {
        CalculateEquityInteractor withRealCalculator = new CalculateEquityInteractor(this.presenter);

        withRealCalculator.execute(input("A♠ A♥", "2♣ 7♦ 9♣ J♦", "K♠ K♥"));

        CalculateEquityOutputData output = this.presenter.output;
        assertEquals(42 / 44.0, output.getWin(), EXACT);
        assertEquals(2 / 44.0, output.getLose(), EXACT);
        assertEquals("Pair", output.getHandName());
    }

    @Test
    void needsBothOfTheOpponentsCardsOrNone() {
        String message = "Enter both of the opponent's cards, or leave them empty "
                + "to play against any two cards (you entered %d).";
        assertFailure(input("A♠ K♠", "", "Q♥"), String.format(message, 1));
        assertFailure(input("A♠ K♠", "", "Q♥ Q♦ Q♣"), String.format(message, 3));
    }

    @Test
    void checksTheOpponentsCardsLikeAnyOthers() {
        assertFailure(input("A♠ K♠", "", "Q♥ Zz"), "\"Zz\" " + NOT_A_CARD_ENDING);
        assertFailure(input("A♠ K♠", "", "Q♥ as"),
                "A♠ was entered more than once. Each card can be used only once.");
        assertFailure(input("A♠ K♠", "Q♥ J♦ 2♣", "Q♥ 3♦"),
                "Q♥ was entered more than once. Each card can be used only once.");
    }

    private void assertFailure(CalculateEquityInputData inputData, String expectedMessage) {
        this.presenter = new RecordingPresenter();
        this.calculator = new RecordingCalculator();
        new CalculateEquityInteractor(this.presenter, this.calculator).execute(inputData);

        assertEquals(List.of("fail"), this.presenter.calls);
        assertEquals(expectedMessage, this.presenter.message);
        assertNull(this.presenter.output);
        assertNull(this.calculator.holeCards, "the calculator must not be asked");
    }

    /** Makes input from card texts separated by spaces. */
    private static CalculateEquityInputData input(String holeCards, String boardCards) {
        return new CalculateEquityInputData(texts(holeCards), texts(boardCards));
    }

    /** Makes input that includes the opponent's cards. */
    private static CalculateEquityInputData input(String holeCards, String boardCards, String opponentCards) {
        return new CalculateEquityInputData(texts(holeCards), texts(boardCards), texts(opponentCards));
    }

    private static List<String> texts(String cards) {
        List<String> result = new ArrayList<>();
        for (String text : Arrays.asList(cards.trim().split("\\s+"))) {
            if (!text.isEmpty()) {
                result.add(text);
            }
        }
        return result;
    }

    /** Remembers what the use case reported. */
    private static final class RecordingPresenter implements CalculateEquityOutputBoundary {
        private final List<String> calls = new ArrayList<>();
        private CalculateEquityOutputData output;
        private String message;

        @Override
        public void prepareSuccessView(CalculateEquityOutputData outputData) {
            this.calls.add("success");
            this.output = outputData;
        }

        @Override
        public void prepareFailView(String errorMessage) {
            this.calls.add("fail");
            this.message = errorMessage;
        }
    }

    /** Remembers the cards it was given and answers with fixed chances. */
    private static final class RecordingCalculator extends EquityCalculator {
        private List<Card> holeCards;
        private List<Card> boardCards;
        private List<Card> opponentCards;

        @Override
        public EquityResult calculate(List<Card> hole, List<Card> board) {
            this.holeCards = List.copyOf(hole);
            this.boardCards = List.copyOf(board);
            return new EquityResult(0.5, 0.1, 0.4);
        }

        @Override
        public EquityResult calculateAgainst(List<Card> hole, List<Card> opponent, List<Card> board) {
            this.holeCards = List.copyOf(hole);
            this.opponentCards = List.copyOf(opponent);
            this.boardCards = List.copyOf(board);
            return new EquityResult(0.3, 0.2, 0.5);
        }
    }
}
