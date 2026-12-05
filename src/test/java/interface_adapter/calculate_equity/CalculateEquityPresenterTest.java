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
        this.presenter.prepareSuccessView(new CalculateEquityOutputData.Builder()
                .setCards(List.of("A♠", "K♠"), List.of("Q♠", "J♠", "2♥"))
                .setStreet("FLOP")
                .setChances(0.623, 0.012, 0.365)
                .setExact(true)
                .build());

        CalculateEquityState state = this.viewModel.getState();
        assertTrue(state.hasResult());
        assertEquals("A♠ K♠  |  Q♠ J♠ 2♥", state.getCards());
        assertEquals(List.of("A♠", "K♠"), state.getHoleCards());
        assertEquals(List.of(), state.getOpponentCards());
        assertEquals(List.of("Q♠", "J♠", "2♥"), state.getBoardCards());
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
        this.presenter.prepareSuccessView(new CalculateEquityOutputData.Builder()
                .setCards(List.of("7♦", "2♣"), List.of())
                .setStreet("PREFLOP")
                .setChances(0.3, 0.05, 0.65)
                .build());

        assertEquals("7♦ 2♣  |  no community cards", this.viewModel.getState().getCards());
    }

    @Test
    void showsWhichHandTheChancesAreAgainst() {
        this.presenter.prepareSuccessView(new CalculateEquityOutputData.Builder()
                .setCards(List.of("A♠", "A♥"), List.of())
                .setOpponentCards(List.of("K♠", "K♥"))
                .setStreet("PREFLOP")
                .setChances(0.82, 0.005, 0.175)
                .setExact(true)
                .build());

        CalculateEquityState state = this.viewModel.getState();
        assertEquals("A♠ A♥  vs  K♠ K♥  |  no community cards", state.getCards());
        assertEquals(List.of("A♠", "A♥"), state.getHoleCards());
        assertEquals(List.of("K♠", "K♥"), state.getOpponentCards());
        assertEquals(List.of(), state.getBoardCards());
        assertEquals("Exact: every way the remaining community cards can fall was counted, "
                + "against the opponent's two cards.", state.getMethod());
    }

    @Test
    void describesTheStartingHandBeforeTheFlopOnly() {
        CalculateEquityOutputData.Builder aceKing = new CalculateEquityOutputData.Builder()
                .setCards(List.of("A♠", "K♠"), List.of())
                .setStreet("PREFLOP")
                .setStartingHand(8, 169, 0.9789);

        this.presenter.prepareSuccessView(aceKing.build());
        CalculateEquityState before = this.viewModel.getState();
        assertEquals("Starting hand: ranked 8th of 169, in the top 2.1% of all starting hands.",
                before.getStartingHand());
        assertEquals("", before.getHandName());

        this.presenter.prepareSuccessView(aceKing.setCards(List.of("A♠", "K♠"), List.of("Q♠", "J♠", "2♥"))
                .setStreet("FLOP").setHandName("High Card").build());
        CalculateEquityState after = this.viewModel.getState();
        assertEquals("", after.getStartingHand());
        assertEquals("Your hand: High Card", after.getHandName());
    }

    @Test
    void writesRanksAsOrdinals() {
        assertEquals("1st", CalculateEquityPresenter.ordinal(1));
        assertEquals("2nd", CalculateEquityPresenter.ordinal(2));
        assertEquals("3rd", CalculateEquityPresenter.ordinal(3));
        assertEquals("4th", CalculateEquityPresenter.ordinal(4));
        assertEquals("11th", CalculateEquityPresenter.ordinal(11));
        assertEquals("12th", CalculateEquityPresenter.ordinal(12));
        assertEquals("13th", CalculateEquityPresenter.ordinal(13));
        assertEquals("21st", CalculateEquityPresenter.ordinal(21));
        assertEquals("22nd", CalculateEquityPresenter.ordinal(22));
        assertEquals("23rd", CalculateEquityPresenter.ordinal(23));
        assertEquals("101st", CalculateEquityPresenter.ordinal(101));
        assertEquals("112th", CalculateEquityPresenter.ordinal(112));
        assertEquals("169th", CalculateEquityPresenter.ordinal(169));
    }

    @Test
    void showsTheReasonAndTakesAwayTheEarlierChancesOnFailure() {
        this.presenter.prepareSuccessView(output("FLOP", true));

        this.presenter.prepareFailView("A♠ was entered more than once. Each card can be used only once.");

        CalculateEquityState state = this.viewModel.getState();
        assertFalse(state.hasResult());
        assertEquals("A♠ was entered more than once. Each card can be used only once.", state.getErrorMessage());
        assertEquals("", state.getCards());
        assertEquals(List.of(), state.getHoleCards());
        assertEquals(List.of(), state.getBoardCards());
        assertEquals("", state.getWinText());
        assertEquals(0.0, state.getWin(), EXACT);
        assertEquals(2, this.published.size());
    }

    private String situationShownFor(String street) {
        this.presenter.prepareSuccessView(output(street, true));
        return this.viewModel.getState().getSituation();
    }

    private static CalculateEquityOutputData output(String street, boolean exact) {
        return new CalculateEquityOutputData.Builder()
                .setCards(List.of("A♠", "K♠"), List.of())
                .setStreet(street)
                .setChances(0.5, 0.1, 0.4)
                .setExact(exact)
                .build();
    }
}
