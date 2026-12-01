package view;

import java.awt.event.KeyEvent;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

import interface_adapter.ViewManagerModel;
import interface_adapter.calculate_equity.CalculateEquityController;
import interface_adapter.calculate_equity.CalculateEquityPresenter;
import interface_adapter.calculate_equity.CalculateEquityViewModel;
import org.junit.jupiter.api.Test;
import use_case.calculate_equity.CalculateEquityInteractor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OddsScreenTest {
    @Test
    void picksCardsWithMouseAndKeyboardAndShowsTheTeamCalculatorsAnswer() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ViewManagerModel navigation = new ViewManagerModel();
            CalculateEquityViewModel model = new CalculateEquityViewModel();
            CalculateEquityInteractor calculate = new CalculateEquityInteractor(new CalculateEquityPresenter(model));
            EquityView view = new EquityView(navigation, model,
                    new CalculateEquityController(calculate), UseCaseQueue.immediate());

            click(view, "AS");
            assertFalse(view.isShowingResult());
            assertTrue(view.getMessage().contains("two hole cards"));

            assertTrue(view.pressKey(KeyEvent.VK_A, 0));
            assertTrue(view.pressKey(KeyEvent.VK_H, 0));
            assertEquals(List.of("AS", "AH"), view.getHoleCards());
            assertTrue(view.isShowingResult());
            assertTrue(model.getState().getWin() > 0.8);

            click(view, "JS");
            assertFalse(view.isShowingResult());
            click(view, "QS");
            click(view, "KS");
            click(view, "10S");
            click(view, "9S");
            assertTrue(view.isShowingResult());
            assertEquals("100.0%", model.getState().getWinText());

            assertTrue(view.pressKey(KeyEvent.VK_X, 0));
            assertEquals(List.of(), view.getBoardCards());
            assertFalse(view.isShowingResult());
            assertTrue(view.pressKey(KeyEvent.VK_ESCAPE, 0));
            assertEquals(MainMenuView.VIEW_NAME, navigation.getState());
        });
    }

    @Test
    void editingAndClearingBeforeAQueuedCalculationDoesNotPublishOldResults() throws Exception {
        UseCaseQueue queue = UseCaseQueue.background();
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch drained = new CountDownLatch(1);
        AtomicInteger calculations = new AtomicInteger();
        queue.submit(() -> {
            try {
                release.await(5, TimeUnit.SECONDS);
            }
            catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            SwingUtilities.invokeAndWait(() -> {
                CalculateEquityController controller = new CalculateEquityController(input -> calculations.incrementAndGet());
                EquityView view = new EquityView(new ViewManagerModel(), new CalculateEquityViewModel(), controller, queue);
                click(view, "AS");
                click(view, "AH");
                view.pressKey(KeyEvent.VK_X, 0);
            });
            queue.submit(drained::countDown);
        }
        finally {
            release.countDown();
        }
        assertTrue(drained.await(5, TimeUnit.SECONDS));
        assertEquals(0, calculations.get());
    }

    private static void click(EquityView view, String id) {
        double[] point = view.facePoint(id);
        view.clickAt(point[0], point[1]);
    }
}
