package interface_adapter.view_history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import use_case.view_history.HandResult;
import use_case.view_history.HandSummary;
import use_case.view_history.ViewHistoryHandOutputData;
import use_case.view_history.ViewHistoryListOutputData;

class ViewHistoryPresenterTest {
    private static final Instant MORNING = Instant.parse("2026-11-30T10:05:00Z");
    private static final Instant NOON = Instant.parse("2026-11-30T12:00:00Z");

    private ViewHistoryViewModel model;
    private ViewHistoryPresenter presenter;
    private int notifications;

    @BeforeEach
    void setUp() {
        this.model = new ViewHistoryViewModel();
        this.model.addPropertyChangeListener(event -> this.notifications++);
        this.presenter = new ViewHistoryPresenter(this.model, ZoneOffset.UTC);
    }

    @Test
    void needsAViewModelAndATimeZone() {
        assertThrows(IllegalArgumentException.class, () -> new ViewHistoryPresenter(null,
                ZoneOffset.UTC));
        assertThrows(IllegalArgumentException.class, () -> new ViewHistoryPresenter(this.model,
                null));
    }

    @Test
    void writesOneRowPerHandWithDateResultAndChips() {
        this.presenter.prepareListView(list());

        ViewHistoryState state = this.model.getState();
        assertEquals(List.of("b", "a", "c"), state.getHandIds());
        assertEquals(List.of("2026-11-30 12:00   Won   +40 chips",
                "2026-11-30 10:05   Lost   -25 chips",
                "2026-11-30 10:05   Split   +0 chips"), state.getRows());
        assertFalse(state.hasSelection());
        assertEquals("", state.getMessage());
        assertEquals(1, this.notifications);
    }

    @Test
    void showsDatesInTheGivenTimeZone() {
        ViewHistoryPresenter toronto = new ViewHistoryPresenter(this.model,
                ZoneId.of("America/Toronto"));

        toronto.prepareListView(new ViewHistoryListOutputData(
                List.of(new HandSummary("a", NOON, HandResult.WON, 1))));

        assertTrue(this.model.getState().getRows().get(0).startsWith("2026-11-30 07:00"));
    }

    @Test
    void showsALostHandNextToTheList() {
        this.presenter.prepareListView(list());
        HandSummary summary = new HandSummary("a", MORNING, HandResult.LOST, -25);

        this.presenter.prepareHandView(new ViewHistoryHandOutputData(summary, "A♠ K♥", "Opponent",
                "Q♦ Q♣",
                List.of("2♣", "7♦", "J♠"), List.of("FLOP: You folds"), "Opponent"));

        ViewHistoryState state = this.model.getState();
        assertEquals(List.of("b", "a", "c"), state.getHandIds());
        assertTrue(state.hasSelection());
        assertEquals("a", state.getSelectedHandId());
        assertEquals("Hand played 2026-11-30 10:05", state.getTitle());
        assertEquals("Your cards: A♠ K♥", state.getYourCards());
        assertEquals("Opponent's cards: Q♦ Q♣", state.getOpponentCards());
        assertEquals("Community cards: 2♣ 7♦ J♠", state.getBoardCards());
        assertEquals(List.of("FLOP: You folds"), state.getActions());
        assertEquals("Opponent won the pot (-25 chips).", state.getOutcome());
    }

    @Test
    void describesAWonHandThatEndedBeforeTheFlop() {
        HandSummary summary = new HandSummary("b", NOON, HandResult.WON, 40);

        this.presenter.prepareHandView(new ViewHistoryHandOutputData(summary, "A♠ A♥", "Opponent",
                "7♣ 2♦",
                List.of(), List.of(), "You"));

        assertEquals("Community cards: none (the hand ended before the flop)",
                this.model.getState().getBoardCards());
        assertEquals("You won the pot (+40 chips).", this.model.getState().getOutcome());
    }

    @Test
    void describesASplitPot() {
        HandSummary summary = new HandSummary("c", NOON, HandResult.SPLIT, 0);

        this.presenter.prepareHandView(new ViewHistoryHandOutputData(summary, "A♠ K♥", "Opponent",
                "A♦ K♣",
                List.of(), List.of(), null));

        assertEquals("The pot was split (+0 chips).", this.model.getState().getOutcome());
    }

    @Test
    void emptyHistoryClearsTheListAndShowsTheMessage() {
        this.presenter.prepareListView(list());

        this.presenter.prepareEmptyView("No hands yet.");

        assertEquals(List.of(), this.model.getState().getRows());
        assertEquals("No hands yet.", this.model.getState().getMessage());
    }

    @Test
    void failureKeepsTheListButClearsTheSelection() {
        this.presenter.prepareListView(list());
        this.presenter.prepareHandView(new ViewHistoryHandOutputData(new HandSummary("a", MORNING,
                HandResult.LOST,
                -25), "A♠ K♥", "Opponent", "Q♦ Q♣", List.of(), List.of("x"), "Opponent"));

        this.presenter.prepareFailView("Gone.");

        ViewHistoryState state = this.model.getState();
        assertEquals(3, state.getRows().size());
        assertFalse(state.hasSelection());
        assertEquals(List.of(), state.getActions());
        assertEquals("Gone.", state.getMessage());
    }

    @Test
    void writesChipChangesWithTheirSign() {
        assertEquals("+5 chips", ViewHistoryPresenter.chips(5));
        assertEquals("-5 chips", ViewHistoryPresenter.chips(-5));
        assertEquals("+0 chips", ViewHistoryPresenter.chips(0));
    }

    @Test
    void viewModelCanStopNotifying() {
        List<Object> seen = new ArrayList<>();
        java.beans.PropertyChangeListener listener = seen::add;
        this.model.addPropertyChangeListener(listener);
        this.model.removePropertyChangeListener(listener);

        this.presenter.prepareEmptyView("x");

        assertEquals(0, seen.size());
        assertEquals(ViewHistoryViewModel.VIEW_NAME, this.model.getViewName());
    }

    @Test
    void stateRefusesRowsWithoutIdentifiers() {
        assertThrows(IllegalArgumentException.class,
                () -> new ViewHistoryState.Builder().setList(List.of("a"), List.of()));
    }

    private static ViewHistoryListOutputData list() {
        return new ViewHistoryListOutputData(List.of(new HandSummary("b", NOON, HandResult.WON, 40),
                new HandSummary("a", MORNING, HandResult.LOST, -25),
                new HandSummary("c", MORNING, HandResult.SPLIT, 0)));
    }
}
