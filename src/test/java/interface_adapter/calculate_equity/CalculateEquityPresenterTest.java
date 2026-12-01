package interface_adapter.calculate_equity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import use_case.calculate_equity.CalculateEquityOutputData;

class CalculateEquityPresenterTest {
    private static final double EXACT = 1e-12;

    private CalculateEquityViewModel viewModel;
    private CalculateEquityPresenter presenter;
    private List<Object> published;

    @BeforeEach
    void setUp() {
        this.viewModel = new CalculateEquityViewModel();
        this.presenter = new CalculateEquityPresenter(this.viewModel);
        this.published = new ArrayList<>();
        this.viewModel.addPropertyChangeListener(event -> this.published.add(event.getNewValue()));
    }

    @Test
    void needsAViewModel() {
        assertThrows(IllegalArgumentException.class, () -> new CalculateEquityPresenter(null));
    }

    @Test
    void showsTheChancesAsPercentages() {
        this.presenter.prepareSuccessView(new CalculateEquityOutputData(List.of("A♠", "K♠"),
                List.of("Q♠", "J♠", "2♥"), "FLOP", 0.623, 0.012, 0.365, true));

        CalculateEquityState state = this.viewModel.getState();
        assertTrue(state.hasResult());
        assertEquals("A♠ K♠  |  Q♠ J♠ 2♥", state.getCards());
        assertEquals("On the flop", state.getSituation());
        assertEquals("62.3%", state.getWinText());
        assertEquals("1.2%", state.getTieText());
        assertEquals("36.5%", state.getLoseText());
        assertEquals("62.9%", state.getEquityText());
        assertEquals(0.623, state.getWin(), EXACT);
        assertEquals(0.012, state.getTie(), EXACT);
        assertEquals(0.365, state.getLose(), EXACT);
        assertEquals("", state.getErrorMessage());
        assertEquals(List.of(state), this.published);
    }

    @Test
    void explainsHowTheChancesWereWorkedOut() {
        this.presenter.prepareSuccessView(output("FLOP", true));
        assertTrue(this.viewModel.getState().getMethod().startsWith("Exact: every way the remaining cards"));

        this.presenter.prepareSuccessView(output("PREFLOP", false));
        assertTrue(this.viewModel.getState().getMethod().startsWith("Before the flop the chances are read"));
    }

    @Test
    void namesTheBettingRound() {
        assertEquals("Before the flop", situationShownFor("PREFLOP"));
        assertEquals("On the flop", situationShownFor("FLOP"));
        assertEquals("On the turn", situationShownFor("TURN"));
        assertEquals("On the river", situationShownFor("RIVER"));
        assertEquals("", situationShownFor("SHOWDOWN"));
    }

    @Test
    void saysWhenThereAreNoCommunityCards() {
        this.presenter.prepareSuccessView(new CalculateEquityOutputData(List.of("7♦", "2♣"), List.of(),
                "PREFLOP", 0.3, 0.05, 0.65, false));

        assertEquals("7♦ 2♣  |  no community cards", this.viewModel.getState().getCards());
    }

    @Test
    void showsTheReasonAndTakesAwayTheEarlierChancesOnFailure() {
        this.presenter.prepareSuccessView(output("FLOP", true));

        this.presenter.prepareFailView("A♠ was entered more than once. Each card can be used only once.");

        CalculateEquityState state = this.viewModel.getState();
        assertFalse(state.hasResult());
        assertEquals("A♠ was entered more than once. Each card can be used only once.", state.getErrorMessage());
        assertEquals("", state.getCards());
        assertEquals("", state.getWinText());
        assertEquals(0.0, state.getWin(), EXACT);
        assertEquals(2, this.published.size());
    }

    private String situationShownFor(String street) {
        this.presenter.prepareSuccessView(output(street, true));
        return this.viewModel.getState().getSituation();
    }

    private static CalculateEquityOutputData output(String street, boolean exact) {
        return new CalculateEquityOutputData(List.of("A♠", "K♠"), List.of(), street, 0.5, 0.1, 0.4, exact);
    }
}
