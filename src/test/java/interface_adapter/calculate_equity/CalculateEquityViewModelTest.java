package interface_adapter.calculate_equity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;

class CalculateEquityViewModelTest {

    @Test
    void startsWithNothingWorkedOut() {
        CalculateEquityViewModel viewModel = new CalculateEquityViewModel();

        assertEquals("equity", viewModel.getViewName());
        assertFalse(viewModel.getState().hasResult());
        assertEquals("", viewModel.getState().getErrorMessage());
    }

    @Test
    void tellsItsListenersAboutEveryNewState() {
        CalculateEquityViewModel viewModel = new CalculateEquityViewModel();
        List<Object> heard = new ArrayList<>();
        PropertyChangeListener listener = event -> heard.add(event.getNewValue());
        viewModel.addPropertyChangeListener(listener);
        CalculateEquityState state = new CalculateEquityState.Builder().setErrorMessage("No.").build();

        viewModel.setState(state);
        viewModel.firePropertyChanged();
        viewModel.firePropertyChanged();
        viewModel.removePropertyChangeListener(listener);
        viewModel.firePropertyChanged();

        assertSame(state, viewModel.getState());
        assertEquals(List.of(state, state), heard);
    }

    @Test
    void offersEachOfThe52CardsOnce() {
        List<String> choices = CalculateEquityViewModel.CARD_CHOICES;

        assertEquals(52, choices.size());
        assertEquals(52, new HashSet<>(choices).size());
        assertEquals("A♠", choices.get(0));
        assertEquals("2♣", choices.get(51));
        assertTrue(choices.contains("10♥"));
        assertThrows(UnsupportedOperationException.class, () -> choices.add("A♠"));
    }
}
