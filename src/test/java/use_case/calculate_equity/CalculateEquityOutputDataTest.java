package use_case.calculate_equity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalculateEquityOutputDataTest {
    private static final double EXACT = 1e-12;

    @Test
    void holdsEverythingItWasGiven() {
        CalculateEquityOutputData output = new CalculateEquityOutputData.Builder()
                .setCards(List.of("A♠", "A♥"), List.of("K♦", "7♣", "2♥"))
                .setOpponentCards(List.of("Q♣", "Q♦"))
                .setStreet("FLOP")
                .setChances(0.8, 0.05, 0.15)
                .setExact(true)
                .setStartingHand(1, 169, 0.995)
                .setHandName("Pair")
                .build();

        assertEquals(List.of("A♠", "A♥"), output.getHoleCards());
        assertEquals(List.of("K♦", "7♣", "2♥"), output.getBoardCards());
        assertEquals(List.of("Q♣", "Q♦"), output.getOpponentCards());
        assertEquals("FLOP", output.getStreet());
        assertEquals(0.8, output.getWin(), EXACT);
        assertEquals(0.05, output.getTie(), EXACT);
        assertEquals(0.15, output.getLose(), EXACT);
        assertTrue(output.isExact());
        assertEquals(1, output.getStartingHandRank());
        assertEquals(169, output.getStartingHandKinds());
        assertEquals(0.995, output.getShareOfWeakerHands(), EXACT);
        assertEquals("Pair", output.getHandName());
    }

    @Test
    void startsWithNothingSet() {
        CalculateEquityOutputData output = new CalculateEquityOutputData.Builder().build();

        assertEquals(List.of(), output.getHoleCards());
        assertEquals(List.of(), output.getBoardCards());
        assertEquals(List.of(), output.getOpponentCards());
        assertEquals("", output.getStreet());
        assertEquals(0.0, output.getWin(), EXACT);
        assertFalse(output.isExact());
        assertEquals(0, output.getStartingHandRank());
        assertEquals("", output.getHandName());
    }

    @Test
    void theShareOfThePotCountsHalfOfEachTie() {
        CalculateEquityOutputData output = new CalculateEquityOutputData.Builder().setChances(0.6, 0.2, 0.2).build();

        assertEquals(0.7, output.getEquity(), EXACT);
    }

    @Test
    void isNotChangedByLaterChangesToTheListsItWasGiven() {
        List<String> board = new ArrayList<>(List.of("Q♠", "J♠", "10♠"));
        CalculateEquityOutputData output = new CalculateEquityOutputData.Builder()
                .setCards(List.of("A♠", "K♠"), board).build();

        board.clear();

        assertEquals(List.of("Q♠", "J♠", "10♠"), output.getBoardCards());
        assertThrows(UnsupportedOperationException.class, () -> output.getBoardCards().clear());
    }
}
