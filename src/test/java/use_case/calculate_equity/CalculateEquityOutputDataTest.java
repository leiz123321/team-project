package use_case.calculate_equity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalculateEquityOutputDataTest {
    private static final double EXACT = 1e-12;

    @Test
    void holdsTheCardsAndTheirChances() {
        CalculateEquityOutputData output = new CalculateEquityOutputData(List.of("A♠", "A♥"), List.of(),
                "PREFLOP", 0.8, 0.05, 0.15, false);

        assertEquals(List.of("A♠", "A♥"), output.getHoleCards());
        assertEquals(List.of(), output.getBoardCards());
        assertEquals("PREFLOP", output.getStreet());
        assertEquals(0.8, output.getWin(), EXACT);
        assertEquals(0.05, output.getTie(), EXACT);
        assertEquals(0.15, output.getLose(), EXACT);
        assertFalse(output.isExact());
    }

    @Test
    void theShareOfThePotCountsHalfOfEachTie() {
        CalculateEquityOutputData output = new CalculateEquityOutputData(List.of("A♠", "A♥"), List.of(),
                "PREFLOP", 0.6, 0.2, 0.2, false);

        assertEquals(0.7, output.getEquity(), EXACT);
    }

    @Test
    void isNotChangedByLaterChangesToTheListsItWasGiven() {
        List<String> board = new ArrayList<>(List.of("Q♠", "J♠", "10♠"));
        CalculateEquityOutputData output = new CalculateEquityOutputData(List.of("A♠", "K♠"), board,
                "FLOP", 0.5, 0.0, 0.5, true);

        board.clear();

        assertEquals(List.of("Q♠", "J♠", "10♠"), output.getBoardCards());
        assertThrows(UnsupportedOperationException.class, () -> output.getBoardCards().clear());
    }
}
