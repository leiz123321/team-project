package use_case.view_history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import data_access.InMemoryHandHistoryDataAccessObject;
import entity.HandRecord;

class ViewHistoryInteractorTest {
    private static final String HUMAN = "You";
    private static final String OPPONENT = "Opponent";

    private InMemoryHandHistoryDataAccessObject history;
    private RecordingPresenter presenter;
    private ViewHistoryInteractor interactor;

    @BeforeEach
    void setUp() {
        this.history = new InMemoryHandHistoryDataAccessObject();
        this.presenter = new RecordingPresenter();
        this.interactor = new ViewHistoryInteractor(this.history, this.presenter, HUMAN);
    }

    @Test
    void needsAHistoryAPresenterAndTheHumansName() {
        assertThrows(IllegalArgumentException.class, () -> new ViewHistoryInteractor(null,
                this.presenter, HUMAN));
        assertThrows(IllegalArgumentException.class, () -> new ViewHistoryInteractor(this.history,
                null, HUMAN));
        assertThrows(IllegalArgumentException.class,
                () -> new ViewHistoryInteractor(this.history, this.presenter, null));
    }

    @Test
    void saysSoWhenNoHandHasBeenPlayed() {
        this.interactor.showList();

        assertEquals(List.of("empty"), this.presenter.calls);
        assertEquals(ViewHistoryInteractor.NO_HANDS, this.presenter.message);
    }

    @Test
    void listsTheHandsNewestFirstFromTheHumansPointOfView() {
        // Saved oldest first, as the game saves them. The human is the small blind in the
        // first hand and the big blind in the second, so the player order differs.
        this.history.save(record("first", "2026-11-30T10:00:00Z", List.of(HUMAN, OPPONENT), HUMAN,
                List.of(40, -40)));
        this.history.save(record("second", "2026-11-30T11:00:00Z", List.of(OPPONENT, HUMAN),
                OPPONENT, List.of(25, -25)));
        this.history.save(record("third", "2026-11-30T12:00:00Z", List.of(HUMAN, OPPONENT), null,
                List.of(0, 0)));

        this.interactor.showList();

        assertEquals(List.of("list"), this.presenter.calls);
        List<HandSummary> hands = this.presenter.list.getHands();
        assertEquals(3, hands.size());
        assertSummary(hands.get(0), "third", "2026-11-30T12:00:00Z", HandResult.SPLIT, 0);
        assertSummary(hands.get(1), "second", "2026-11-30T11:00:00Z", HandResult.LOST, -25);
        assertSummary(hands.get(2), "first", "2026-11-30T10:00:00Z", HandResult.WON, 40);
    }

    @Test
    void showsEveryDetailOfTheSelectedHand() {
        List<String> actions = List.of("PREFLOP: Opponent posts blind 5",
                "PREFLOP: You posts blind 10",
                "PREFLOP: Opponent calls 5", "FLOP: You checks", "FLOP: Opponent bets 20",
                "FLOP: You folds",
                "FLOP: Opponent wins 40");
        this.history.save(new HandRecord("hand-1", Instant.parse("2026-11-30T10:00:00Z"),
                List.of(OPPONENT, HUMAN),
                List.of("Q♦ Q♣", "A♠ K♥"), List.of("2♣", "7♦", "J♠"), actions, OPPONENT, List.of(20,
                -20)));
        this.history.save(record("hand-2", "2026-11-30T11:00:00Z", List.of(HUMAN, OPPONENT), HUMAN,
                List.of(5, -5)));

        this.interactor.showHand(new ViewHistoryInputData("hand-1"));

        assertEquals(List.of("hand"), this.presenter.calls);
        ViewHistoryHandOutputData hand = this.presenter.hand;
        assertSummary(hand.getSummary(), "hand-1", "2026-11-30T10:00:00Z", HandResult.LOST, -20);
        assertEquals("A♠ K♥", hand.getHumanCards());
        assertEquals(OPPONENT, hand.getOpponentName());
        assertEquals("Q♦ Q♣", hand.getOpponentCards());
        assertEquals(List.of("2♣", "7♦", "J♠"), hand.getBoardCards());
        assertEquals(actions, hand.getActions());
        assertEquals(OPPONENT, hand.getWinnerName());
    }

    @Test
    void showsASplitPotWithoutAWinner() {
        this.history.save(record("split", "2026-11-30T10:00:00Z", List.of(HUMAN, OPPONENT), null,
                List.of(0, 0)));

        this.interactor.showHand(new ViewHistoryInputData("split"));

        assertEquals(HandResult.SPLIT, this.presenter.hand.getSummary().getResult());
        assertNull(this.presenter.hand.getWinnerName());
    }

    @Test
    void reportsAHandThatIsNotInTheHistory() {
        this.history.save(record("hand-1", "2026-11-30T10:00:00Z", List.of(HUMAN, OPPONENT), HUMAN,
                List.of(5, -5)));

        this.interactor.showHand(new ViewHistoryInputData("missing"));

        assertEquals(List.of("fail"), this.presenter.calls);
        assertEquals(ViewHistoryInteractor.NOT_FOUND, this.presenter.message);
    }

    @Test
    void handlesARecordWithoutTheHumanPlayer() {
        // A record from another program, or a renamed player, still lists without failing.
        this.history.save(record("other", "2026-11-30T10:00:00Z", List.of("Ann", "Bob"), "Ann",
                List.of(5, -5)));

        this.interactor.showList();
        this.interactor.showHand(new ViewHistoryInputData("other"));

        assertSummary(this.presenter.list.getHands().get(0), "other", "2026-11-30T10:00:00Z",
                HandResult.LOST, 0);
        assertEquals("", this.presenter.hand.getHumanCards());
        assertEquals("Bob", this.presenter.hand.getOpponentName());
    }

    @Test
    void reportsAHistoryThatCannotBeRead() {
        ViewHistoryDataAccessInterface broken = () -> {
            throw new UncheckedIOException(new IOException("disk error"));
        };
        ViewHistoryInteractor failing = new ViewHistoryInteractor(broken, this.presenter, HUMAN);

        failing.showList();
        failing.showHand(new ViewHistoryInputData("any"));

        assertEquals(List.of("fail", "fail"), this.presenter.calls);
        assertEquals(ViewHistoryInteractor.UNREADABLE, this.presenter.message);
    }

    @Test
    void outputListsCannotBeChangedFromOutside() {
        List<HandSummary> summaries = new ArrayList<>();
        ViewHistoryListOutputData output = new ViewHistoryListOutputData(summaries);
        summaries.add(new HandSummary("x", Instant.EPOCH, HandResult.WON, 1));

        assertEquals(0, output.getHands().size());
        assertThrows(UnsupportedOperationException.class, () -> output.getHands().add(null));
    }

    private static HandRecord record(String id, String playedAt, List<String> names, String winner,
                                     List<Integer> chipChanges) {
        return new HandRecord(id, Instant.parse(playedAt), names, List.of("2♠ 3♠", "4♥ 5♥"),
                List.of(),
                List.of(), winner, chipChanges);
    }

    private static void assertSummary(HandSummary summary, String id, String playedAt,
            HandResult result,
                                      int chipChange) {
        assertEquals(id, summary.getHandId());
        assertEquals(Instant.parse(playedAt), summary.getPlayedAt());
        assertEquals(result, summary.getResult());
        assertEquals(chipChange, summary.getChipChange());
    }

    /** Remembers what the interactor reported, in order. */
    private static final class RecordingPresenter implements ViewHistoryOutputBoundary {
        private final List<String> calls = new ArrayList<>();
        private ViewHistoryListOutputData list;
        private ViewHistoryHandOutputData hand;
        private String message;

        @Override
        public void prepareListView(ViewHistoryListOutputData outputData) {
            this.calls.add("list");
            this.list = outputData;
        }

        @Override
        public void prepareHandView(ViewHistoryHandOutputData outputData) {
            this.calls.add("hand");
            this.hand = outputData;
        }

        @Override
        public void prepareEmptyView(String text) {
            this.calls.add("empty");
            this.message = text;
        }

        @Override
        public void prepareFailView(String text) {
            this.calls.add("fail");
            this.message = text;
        }
    }
}
