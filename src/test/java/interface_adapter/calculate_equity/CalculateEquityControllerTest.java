package interface_adapter.calculate_equity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import use_case.calculate_equity.CalculateEquityInputBoundary;
import use_case.calculate_equity.CalculateEquityInputData;

class CalculateEquityControllerTest {

    @Test
    void needsAUseCaseToRun() {
        assertThrows(IllegalArgumentException.class, () -> new CalculateEquityController(null));
    }

    @Test
    void passesOnTheChosenCards() {
        List<CalculateEquityInputData> requests = new ArrayList<>();
        CalculateEquityController controller = new CalculateEquityController(requests::add);

        controller.execute(List.of("A♠", "K♠"), List.of("Q♠", "J♠", "10♠"), List.of("2♥", "2♦"));

        assertEquals(1, requests.size());
        assertEquals(List.of("A♠", "K♠"), requests.get(0).getHoleCards());
        assertEquals(List.of("Q♠", "J♠", "10♠"), requests.get(0).getBoardCards());
        assertEquals(List.of("2♥", "2♦"), requests.get(0).getOpponentCards());
    }

    @Test
    void leavesOutEmptySlotsAndTrimsSpaces() {
        List<CalculateEquityInputData> requests = new ArrayList<>();
        CalculateEquityInputBoundary interactor = requests::add;
        CalculateEquityController controller = new CalculateEquityController(interactor);

        controller.execute(Arrays.asList(" A♠ ", ""), Arrays.asList("", null, "Q♠", "   ", "J♥"),
                Arrays.asList("", null));
        controller.execute(null, null, null);

        assertEquals(List.of("A♠"), requests.get(0).getHoleCards());
        assertEquals(List.of("Q♠", "J♥"), requests.get(0).getBoardCards());
        assertEquals(List.of(), requests.get(0).getOpponentCards());
        assertEquals(List.of(), requests.get(1).getHoleCards());
        assertEquals(List.of(), requests.get(1).getBoardCards());
        assertEquals(List.of(), requests.get(1).getOpponentCards());
    }
}
