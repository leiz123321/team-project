package interface_adapter.view_history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import use_case.view_history.ViewHistoryInputBoundary;
import use_case.view_history.ViewHistoryInputData;

class ViewHistoryControllerTest {

    @Test
    void needsAnInteractor() {
        assertThrows(IllegalArgumentException.class, () -> new ViewHistoryController(null));
    }

    @Test
    void passesEachRequestToTheUseCase() {
        List<String> calls = new ArrayList<>();
        ViewHistoryInputBoundary interactor = new ViewHistoryInputBoundary() {
            @Override
            public void showList() {
                calls.add("list");
            }

            @Override
            public void showHand(ViewHistoryInputData inputData) {
                calls.add("hand " + inputData.getHandId());
            }
        };
        ViewHistoryController controller = new ViewHistoryController(interactor);

        controller.showList();
        controller.showHand("abc");

        assertEquals(List.of("list", "hand abc"), calls);
    }
}
