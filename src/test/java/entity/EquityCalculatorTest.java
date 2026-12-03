package entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class EquityCalculatorTest {
    private static final double EXACT = 1e-12;

    private final EquityCalculator calculator = new EquityCalculator();

    @Test
    void aRoyalFlushOnTheRiverBeatsTheOpponentsHandEveryTime() {
        EquityResult result = this.calculator.calculateAgainst(Cards.cards("A♠ K♠"), Cards.cards("Q♥ Q♦"),
                Cards.cards("Q♠ J♠ 10♠ 2♥ 3♦"));

        assertEquals(1.0, result.getWin(), EXACT);
        assertEquals(0.0, result.getTie(), EXACT);
        assertEquals(0.0, result.getLose(), EXACT);
    }

    @Test
    void bothPlayersPlayingTheBoardOnTheRiverSplitThePot() {
        EquityResult result = this.calculator.calculateAgainst(Cards.cards("2♥ 3♦"), Cards.cards("4♥ 5♦"),
                Cards.cards("A♠ K♠ Q♠ J♠ 10♠"));

        assertEquals(1.0, result.getTie(), EXACT);
    }

    @Test
    void onTheTurnTwoKingsWinOnlyWhenTheRiverIsAKing() {
        // Two kings are left among the 44 unseen cards, and nothing else helps the kings.
        EquityResult result = this.calculator.calculateAgainst(Cards.cards("A♠ A♥"), Cards.cards("K♠ K♥"),
                Cards.cards("2♣ 7♦ 9♣ J♦"));

        assertEquals(42 / 44.0, result.getWin(), EXACT);
        assertEquals(0.0, result.getTie(), EXACT);
        assertEquals(2 / 44.0, result.getLose(), EXACT);
    }

    @Test
    void beforeTheFlopTheSameRanksInMirroredSuitsAreEvenlyMatched() {
        // Swapping spades and hearts turns every board one player wins into one the other wins.
        EquityResult result = this.calculator.calculateAgainst(Cards.cards("A♠ K♠"), Cards.cards("A♥ K♥"),
                Cards.cards(""));

        assertEquals(result.getWin(), result.getLose(), EXACT);
        // Only a flush in one player's suit decides the hand, so most boards are split.
        assertTrue(result.getTie() > 0.8, "most boards are split: " + result);
    }

    @Test
    void againstAnyTwoCardsTheChancesOnTheRiverAreTheAverageOverEveryOpponentHand() {
        assertIsTheAverageOverEveryOpponentHand(Cards.cards("J♥ 10♥"), Cards.cards("9♥ 8♣ 2♥ K♦ 5♥"));
    }

    @Test
    void againstAnyTwoCardsTheChancesOnTheTurnAreTheAverageOverEveryOpponentHand() {
        assertIsTheAverageOverEveryOpponentHand(Cards.cards("7♣ 7♦"), Cards.cards("A♠ 7♥ Q♣ 3♠"));
    }

    @Test
    void needsTwoDifferentOpponentCardsThatAreNotAlreadyInUse() {
        List<Card> hole = Cards.cards("A♠ K♠");
        List<Card> board = Cards.cards("Q♠ J♠ 10♠");

        assertThrows(IllegalArgumentException.class, () -> this.calculator.calculateAgainst(hole, null, board));
        assertThrows(IllegalArgumentException.class,
                () -> this.calculator.calculateAgainst(hole, Cards.cards("2♥"), board));
        assertThrows(IllegalArgumentException.class,
                () -> this.calculator.calculateAgainst(hole, Cards.cards("2♥ 3♥ 4♥"), board));
        assertThrows(IllegalArgumentException.class,
                () -> this.calculator.calculateAgainst(hole, Cards.cards("A♠ 2♥"), board));
        assertThrows(IllegalArgumentException.class,
                () -> this.calculator.calculateAgainst(hole, Cards.cards("Q♠ 2♥"), board));
        assertThrows(IllegalArgumentException.class,
                () -> this.calculator.calculateAgainst(hole, Arrays.asList(Cards.card("2♥"), null), board));
        assertThrows(IllegalArgumentException.class,
                () -> this.calculator.calculateAgainst(hole, Cards.cards("2♥ 3♥"), Cards.cards("Q♠ J♠")));
    }

    /**
     * Checks that the chances against an opponent holding any two unseen cards
     * equal the average of the chances against each of those hands, every one
     * equally likely.
     */
    private void assertIsTheAverageOverEveryOpponentHand(List<Card> hole, List<Card> board) {
        List<Card> unseen = new ArrayList<>(Cards.fullDeck());
        unseen.removeAll(hole);
        unseen.removeAll(board);
        double win = 0;
        double tie = 0;
        double lose = 0;
        int hands = 0;
        for (int a = 0; a < unseen.size(); a++) {
            for (int b = a + 1; b < unseen.size(); b++) {
                EquityResult against = this.calculator.calculateAgainst(hole,
                        List.of(unseen.get(a), unseen.get(b)), board);
                win += against.getWin();
                tie += against.getTie();
                lose += against.getLose();
                hands++;
            }
        }

        EquityResult anyTwo = this.calculator.calculate(hole, board);
        assertEquals(anyTwo.getWin(), win / hands, EXACT);
        assertEquals(anyTwo.getTie(), tie / hands, EXACT);
        assertEquals(anyTwo.getLose(), lose / hands, EXACT);
    }
}
