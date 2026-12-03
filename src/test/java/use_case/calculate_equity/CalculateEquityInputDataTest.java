package use_case.calculate_equity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalculateEquityInputDataTest {

    @Test
    void keepsTheCardsAsEntered() {
        CalculateEquityInputData input = new CalculateEquityInputData(List.of("A♠", "kd"), List.of("Q♠", "J♠", "Th"));

        assertEquals(List.of("A♠", "kd"), input.getHoleCards());
        assertEquals(List.of("Q♠", "J♠", "Th"), input.getBoardCards());
    }

    @Test
    void hasNoOpponentCardsUnlessGivenSome() {
        assertEquals(List.of(), new CalculateEquityInputData(List.of("A♠", "K♠"), List.of()).getOpponentCards());
        assertEquals(List.of(), new CalculateEquityInputData(List.of(), List.of(), null).getOpponentCards());

        CalculateEquityInputData input = new CalculateEquityInputData(List.of("A♠", "K♠"), List.of(),
                Arrays.asList("Q♥", null));
        assertEquals(List.of("Q♥", ""), input.getOpponentCards());
        assertThrows(UnsupportedOperationException.class, () -> input.getOpponentCards().clear());
    }

    @Test
    void treatsMissingListsAsNoCardsAndMissingCardsAsEmptyTexts() {
        CalculateEquityInputData input = new CalculateEquityInputData(null, Arrays.asList("Q♠", null));

        assertEquals(List.of(), input.getHoleCards());
        assertEquals(List.of("Q♠", ""), input.getBoardCards());
    }

    @Test
    void isNotChangedByLaterChangesToTheListsItWasGiven() {
        List<String> hole = new ArrayList<>(List.of("A♠", "K♠"));
        CalculateEquityInputData input = new CalculateEquityInputData(hole, List.of());

        hole.add("Q♠");

        assertEquals(List.of("A♠", "K♠"), input.getHoleCards());
        assertThrows(UnsupportedOperationException.class, () -> input.getHoleCards().add("Q♠"));
        assertThrows(UnsupportedOperationException.class, () -> input.getBoardCards().add("Q♠"));
    }
}
