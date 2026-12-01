package view;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import interface_adapter.table.CardIds;
import interface_adapter.table.TableEventView;
import interface_adapter.table.TableState;
import view.stage.Stage;
import view.stage.Stage.Slot;
import view.stage.Stage.Spot;
import view.stage.StageTiming;

/**
 * Turns what happened at the table into what is seen on the stage. For each
 * new state of the table the director appends, in the order of the state's
 * events, the cues that show them: chips sliding, cards dealt and turned,
 * the pot going to the winner. Between the cues it tells the {@link TableHud}
 * what to write, at the moment the stage gets there, so that a figure
 * changes when its chips move and not before.
 *
 * <p>How each event is shown:
 * <ul>
 *   <li>the blinds of a new hand: the last hand's cards go back to the deck,
 *       the button goes to the dealer, the two blinds slide out one just
 *       after the other, the four hole cards are dealt one at a time, the
 *       small blind's first, and the human's two are turned;</li>
 *   <li>a call, a bet, a raise: chips slide from the stack to the bet; a
 *       refund: chips slide back; a check: nothing moves;</li>
 *   <li>a fold: the cards go back to the deck;</li>
 *   <li>the flop, the turn, the river: both bets slide into the pot, the new
 *       cards are dealt face down and turned one by one from the left; when
 *       the board is run out, each street is given a moment;</li>
 *   <li>a showdown: the bets slide into the pot and the opponent's cards are
 *       turned; then, after a held beat, the winning cards are picked out;
 *   </li>
 *   <li>a win: the pot slides to the winner; a split: half to each.</li>
 * </ul>
 *
 * <p>The director keeps its own account of what the stage will show when
 * every cue appended so far has played. After the events of a state it
 * compares that account with the picture the state calls for (see
 * {@link TablePicture}) and corrects whatever differs, so the stage cannot
 * drift away from the state however the events were shown. If the cards
 * differ, or the stage refuses a cue, the table is put down again from the
 * state at once, without animation.
 */
final class TableDirector {

    /** How long the stage takes to come to rest after the table has been put down at once. */
    static final double RESTORE_SECONDS = 6.0;

    private static final double DEAL_STAGGER = 0.16;
    private static final double FLIP_STAGGER = 0.14;
    private static final double BOARD_DEAL_STAGGER = 0.14;
    private static final double BOARD_FLIP_STAGGER = 0.45;
    private static final double BLIND_STAGGER = 0.16;
    private static final double AFTER_COLLECTING = 0.25;
    private static final double BEFORE_DEALING = 0.25;
    private static final double BEFORE_TURNING = 0.12;
    private static final double BETWEEN_ACTIONS = 0.35;
    private static final double BEFORE_GATHERING = 0.3;
    private static final double BEFORE_THE_BOARD = 0.25;
    private static final double BETWEEN_STREETS = 0.7;
    private static final double BEFORE_THE_SHOWDOWN = 0.45;
    private static final double HELD_BEAT = 0.9;
    private static final double AFTER_PICKING_OUT = 0.6;
    private static final double BEFORE_THE_AWARD = 0.2;
    private static final double BEFORE_FOLDING = 0.3;
    private static final int HOLE_CARDS = 2;

    private final Stage stage;
    private final TableHud hud;
    private final String[] cards = new String[Slot.values().length];
    private final boolean[] faceUp = new boolean[Slot.values().length];
    private final int[] chips = new int[Spot.values().length];
    private int dealer = TablePicture.NO_DEALER;
    private boolean winnersPickedOut;
    private boolean started;

    /**
     * Creates the director of a stage. The stage must be empty.
     *
     * @param stage the stage
     * @param hud what is written over it
     */
    TableDirector(Stage stage, TableHud hud) {
        this.stage = stage;
        this.hud = hud;
    }

    /**
     * Puts the table down as a state has it, at once: nothing is dealt,
     * turned, or slid. Whatever was playing is dropped.
     *
     * @param state the state to show
     */
    void restore(TableState state) {
        TablePicture picture = TablePicture.of(state, this.stage.pack());
        this.stage.clear();
        for (Spot spot : Spot.values()) {
            this.chips[spot.ordinal()] = picture.chips(spot);
            this.stage.setChips(spot, picture.chips(spot));
        }
        this.dealer = picture.dealer();
        if (this.dealer != TablePicture.NO_DEALER) {
            this.stage.setDealer(this.dealer == TablePicture.HUMAN_DEALER);
        }
        this.stage.together(() -> {
            for (Slot slot : Slot.values()) {
                forget(slot);
                if (picture.card(slot) != null) {
                    putDown(slot, picture.card(slot));
                }
            }
        });
        this.stage.together(() -> {
            for (Slot slot : Slot.values()) {
                if (picture.isFaceUp(slot) && this.cards[slot.ordinal()] != null) {
                    flip(slot);
                }
            }
        });
        Set<Slot> winners = winnersOf(state);
        this.winnersPickedOut = !winners.isEmpty();
        if (this.winnersPickedOut) {
            this.stage.highlight(winners);
        }
        this.hud.restore(state);
        if (this.winnersPickedOut) {
            this.hud.winners(winners);
        }
        // Everything above takes its time on the stage's clock; moving the clock past it leaves the table at rest.
        this.stage.advanceTo(this.stage.clock() + RESTORE_SECONDS);
    }

    /**
     * Appends the cues that show the events of a new state, corrects the
     * stage where it would not end as the state has it, and finally runs a
     * callback when the stage has played it all.
     *
     * @param state the new state; its events are the ones to show
     * @param settled what to run when the stage has caught up with the state
     */
    void play(TableState state, Runnable settled) {
        this.hud.opponentName(state.getOpponentName());
        try {
            this.started = false;
            show(state);
            reconcile(state);
        }
        catch (IllegalArgumentException | IllegalStateException refused) {
            // The stage would not take a cue, so it is not as this director believes: put it down afresh.
            restore(state);
        }
        this.stage.then(() -> {
            this.hud.settle(state);
            settled.run();
        });
    }

    // -- The events, one by one -------------------------------------------------------------------------------

    private void show(TableState state) {
        List<TableEventView> events = state.getEvents();
        String opening = openingLine(state, events);
        boolean decided = state.isHandOver() && !events.isEmpty();
        boolean boardToCome = false;
        for (TableEventView event : events) {
            boardToCome = boardToCome || isBoard(event.getType());
        }
        boolean runOut = boardToCome;
        this.stage.then(() -> {
            this.hud.caption(opening);
            if (decided) {
                this.hud.handDecided(runOut);
            }
        });
        int index = 0;
        while (index < events.size()) {
            TableEventView event = events.get(index);
            int shown = 1;
            switch (event.getType()) {
                case TableEventView.BLIND:
                    shown = showDeal(state, events, index);
                    break;
                case TableEventView.CALL:
                case TableEventView.BET:
                case TableEventView.RAISE:
                    rest(BETWEEN_ACTIONS);
                    slide(stackOf(event), betOf(event), event.getAmount());
                    break;
                case TableEventView.REFUND:
                    rest(BETWEEN_ACTIONS);
                    slide(betOf(event), stackOf(event), event.getAmount());
                    break;
                case TableEventView.FOLD:
                    showFold();
                    break;
                case TableEventView.FLOP:
                case TableEventView.TURN:
                case TableEventView.RIVER:
                    showBoard(event, index > 0 && isBoard(events.get(index - 1).getType()));
                    break;
                case TableEventView.SHOWDOWN:
                    showShowdown(event);
                    break;
                case TableEventView.WIN:
                    showAward(state, List.of(event));
                    break;
                case TableEventView.SPLIT:
                    shown = showSplit(state, events, index);
                    break;
                default:
                    // A check, or a kind of event this screen does not know: nothing moves.
                    this.started = true;
                    break;
            }
            index += shown;
        }
    }

    /**
     * Returns what the caption says as the stage starts on a state. While a
     * hand is being played that is the state's own sentence. The sentence of
     * a finished hand gives the result away, so the caption then says only
     * what the last action was, and the result is shown when the stage gets
     * to it. A move the language model chose for the opponent is marked as
     * such.
     */
    private static String openingLine(TableState state, List<TableEventView> events) {
        String line = state.getMessage();
        if (state.isHandOver() && !events.isEmpty()) {
            line = "";
            if (isAction(events.get(0).getType())) {
                line = TableWording.sentence(events.get(0));
            }
        }
        return TableWording.attributed(line, state);
    }

    private static boolean isBoard(String type) {
        return TableEventView.FLOP.equals(type) || TableEventView.TURN.equals(type)
                || TableEventView.RIVER.equals(type);
    }

    private static boolean isAction(String type) {
        return TableEventView.FOLD.equals(type) || TableEventView.CHECK.equals(type)
                || TableEventView.CALL.equals(type) || TableEventView.BET.equals(type)
                || TableEventView.RAISE.equals(type);
    }

    /** A new hand: the table is cleared, the blinds go in, and the hole cards are dealt. Returns the blinds shown. */
    private int showDeal(TableState state, List<TableEventView> events, int first) {
        int last = first;
        while (last < events.size() && TableEventView.BLIND.equals(events.get(last).getType())) {
            last++;
        }
        clearTheTable(state);
        seat(state, events);
        rest(BEFORE_DEALING);
        List<Slide> blinds = new ArrayList<>();
        for (TableEventView blind : events.subList(first, last)) {
            blinds.add(new Slide(stackOf(blind), betOf(blind), blind.getAmount()));
        }
        slideTogether(blinds, BLIND_STAGGER);
        dealHoleCards(state);
        return last - first;
    }

    /** The cards of the last hand go back to the deck, and what was written about that hand goes with them. */
    private void clearTheTable(TableState state) {
        int number = state.getHandNumber();
        this.stage.then(() -> {
            this.hud.clearHand();
            this.hud.hideHand();
            this.hud.handNumber(number);
        });
        if (hasCards()) {
            this.stage.collectCards();
            for (Slot slot : Slot.values()) {
                forget(slot);
            }
            this.stage.pause(AFTER_COLLECTING);
            this.started = true;
        }
        this.winnersPickedOut = false;
    }

    /**
     * Makes the chips and the button what they were before the first event
     * of a new hand: nothing in the pot or in front of the players, each
     * stack as it was before its blind, the button at the dealer. Between
     * two hands of a match nothing differs. At the start of a match the
     * stacks appear, or, if only their sizes differ from the match before,
     * the chips slide from the fuller stack to the other.
     */
    private void seat(TableState state, List<TableEventView> events) {
        put(Spot.POT, 0);
        put(Spot.PLAYER_BET, 0);
        put(Spot.OPPONENT_BET, 0);
        int human = state.getHumanChips();
        int opponent = state.getOpponentChips();
        for (TableEventView event : events) {
            if (TableState.HUMAN.equals(event.getActor())) {
                human -= stackChange(event);
            }
            else if (TableState.OPPONENT.equals(event.getActor())) {
                opponent -= stackChange(event);
            }
        }
        int surplus = this.chips[Spot.PLAYER_STACK.ordinal()] - human;
        int shortfall = opponent - this.chips[Spot.OPPONENT_STACK.ordinal()];
        if (surplus == shortfall && surplus > 0) {
            slide(Spot.PLAYER_STACK, Spot.OPPONENT_STACK, surplus);
        }
        else if (surplus == shortfall && surplus < 0) {
            slide(Spot.OPPONENT_STACK, Spot.PLAYER_STACK, -surplus);
        }
        else {
            put(Spot.PLAYER_STACK, human);
            put(Spot.OPPONENT_STACK, opponent);
        }
        moveButton(state.isHumanDealer());
    }

    /** Returns how an event changed its actor's stack: chips paid in count as negative. */
    private static int stackChange(TableEventView event) {
        int change = 0;
        switch (event.getType()) {
            case TableEventView.BLIND:
            case TableEventView.CALL:
            case TableEventView.BET:
            case TableEventView.RAISE:
                change = -event.getAmount();
                break;
            case TableEventView.REFUND:
            case TableEventView.WIN:
            case TableEventView.SPLIT:
                change = event.getAmount();
                break;
            default:
                break;
        }
        return change;
    }

    /** Four cards, one at a time, the small blind's first; then the human's two are turned. */
    private void dealHoleCards(TableState state) {
        List<String> human = state.getHumanCards();
        if (human.size() == HOLE_CARDS) {
            List<Slot> order = new ArrayList<>();
            for (int card = 0; card < HOLE_CARDS; card++) {
                if (state.isHumanDealer()) {
                    order.add(TablePicture.HUMAN_SLOTS.get(card));
                    order.add(TablePicture.OPPONENT_SLOTS.get(card));
                }
                else {
                    order.add(TablePicture.OPPONENT_SLOTS.get(card));
                    order.add(TablePicture.HUMAN_SLOTS.get(card));
                }
            }
            rest(BEFORE_DEALING);
            this.stage.together(() -> {
                for (int i = 0; i < order.size(); i++) {
                    if (i > 0) {
                        this.stage.pause(DEAL_STAGGER);
                    }
                    int own = TablePicture.HUMAN_SLOTS.indexOf(order.get(i));
                    if (own >= 0) {
                        deal(order.get(i), human.get(own));
                    }
                    else {
                        deal(order.get(i), CardIds.BACK);
                    }
                }
            });
            this.stage.pause(BEFORE_TURNING);
            turn(TablePicture.HUMAN_SLOTS, FLIP_STAGGER);
        }
    }

    /** A fold: every card goes back to the deck, the folded hand with the rest. */
    private void showFold() {
        rest(BEFORE_FOLDING);
        this.stage.then(this.hud::hideHand);
        if (hasCards()) {
            this.stage.collectCards();
            for (Slot slot : Slot.values()) {
                forget(slot);
            }
        }
    }

    /**
     * The bets go into the pot; the new community cards are dealt face down
     * and turned one by one. When the board is run out because a player is
     * all in, each street is given a moment before the next.
     */
    private void showBoard(TableEventView event, boolean straightAfterAStreet) {
        gather();
        if (straightAfterAStreet) {
            rest(BETWEEN_STREETS);
        }
        else {
            rest(BEFORE_THE_BOARD);
        }
        List<String> ids = event.getCards();
        List<Slot> slots = new ArrayList<>();
        for (Slot slot : TablePicture.COMMUNITY_SLOTS) {
            if (this.cards[slot.ordinal()] == null && slots.size() < ids.size()) {
                slots.add(slot);
            }
        }
        if (slots.size() < ids.size()) {
            throw new IllegalStateException("no room on the table for " + ids);
        }
        this.stage.together(() -> {
            for (int i = 0; i < slots.size(); i++) {
                if (i > 0) {
                    this.stage.pause(BOARD_DEAL_STAGGER);
                }
                deal(slots.get(i), ids.get(i));
            }
        });
        this.stage.pause(BEFORE_TURNING);
        turn(slots, BOARD_FLIP_STAGGER);
    }

    /** The bets go into the pot; the opponent's cards are turned, and the caption says what they are. */
    private void showShowdown(TableEventView event) {
        gather();
        List<String> ids = event.getCards();
        boolean hidden = CardIds.BACK.equals(this.cards[Slot.OPPONENT_1.ordinal()])
                && CardIds.BACK.equals(this.cards[Slot.OPPONENT_2.ordinal()]);
        if (TableState.OPPONENT.equals(event.getActor()) && hidden && ids.size() == HOLE_CARDS) {
            rest(BEFORE_THE_SHOWDOWN);
            String line = TableWording.sentence(event);
            this.stage.then(() -> this.hud.caption(line));
            this.stage.together(() -> {
                for (int i = 0; i < HOLE_CARDS; i++) {
                    if (i > 0) {
                        this.stage.pause(FLIP_STAGGER);
                    }
                    Slot slot = TablePicture.OPPONENT_SLOTS.get(i);
                    this.stage.revealCard(slot, ids.get(i));
                    this.cards[slot.ordinal()] = ids.get(i);
                    this.faceUp[slot.ordinal()] = true;
                }
            });
            this.started = true;
        }
    }

    /** The pot slides to the winner, and how the hand came out is written when it has arrived. */
    private void showAward(TableState state, List<TableEventView> payouts) {
        gather();
        pickOutWinners(state);
        rest(BEFORE_THE_AWARD);
        List<Slide> slides = new ArrayList<>();
        for (TableEventView payout : payouts) {
            slides.add(new Slide(Spot.POT, stackOf(payout), payout.getAmount()));
        }
        slideTogether(slides, 0.0);
        String result = TableWording.result(state, payouts);
        String reason = TableWording.reason(state);
        if (state.isMatchOver()) {
            String match = TableWording.match(state);
            String hand = TableWording.join(TableWording.capitals(result), reason);
            this.stage.then(() -> this.hud.result(match, hand));
        }
        else {
            this.stage.then(() -> this.hud.result(result, reason));
        }
    }

    /** A split pot: both halves leave the pot together. Returns the events shown. */
    private int showSplit(TableState state, List<TableEventView> events, int first) {
        int last = first;
        while (last < events.size() && TableEventView.SPLIT.equals(events.get(last).getType())) {
            last++;
        }
        showAward(state, events.subList(first, last));
        return last - first;
    }

    /** After a held beat the cards that make the winning hand are picked out. */
    private void pickOutWinners(TableState state) {
        Set<Slot> winners = winnersOf(state);
        if (!this.winnersPickedOut && !winners.isEmpty()) {
            this.stage.pause(HELD_BEAT);
            this.stage.then(() -> this.hud.winners(winners));
            this.stage.highlight(winners);
            this.stage.pause(AFTER_PICKING_OUT);
            this.winnersPickedOut = true;
            this.started = true;
        }
    }

    /** Returns the slots in which the cards of the winning hand lie, as this director has dealt them. */
    private Set<Slot> winnersOf(TableState state) {
        Set<Slot> winners = EnumSet.noneOf(Slot.class);
        for (Slot slot : Slot.values()) {
            String card = this.cards[slot.ordinal()];
            if (card != null && this.faceUp[slot.ordinal()] && state.getWinningCards().contains(card)) {
                winners.add(slot);
            }
        }
        return winners;
    }

    // -- Keeping the stage true ---------------------------------------------------------------------------------

    /**
     * Compares what the stage will show with what the state calls for and
     * corrects the difference: chips are set, the button is moved, and if
     * the cards differ the whole table is put down afresh.
     */
    private void reconcile(TableState state) {
        TablePicture truth = TablePicture.of(state, this.stage.pack());
        boolean sameCards = true;
        for (Slot slot : Slot.values()) {
            String card = this.cards[slot.ordinal()];
            sameCards = sameCards && Objects.equals(card, truth.card(slot))
                    && this.faceUp[slot.ordinal()] == truth.isFaceUp(slot);
        }
        if (sameCards) {
            for (Spot spot : Spot.values()) {
                put(spot, truth.chips(spot));
            }
            if (truth.dealer() != TablePicture.NO_DEALER) {
                moveButton(truth.dealer() == TablePicture.HUMAN_DEALER);
            }
        }
        else {
            restore(state);
        }
    }

    /** Sets the chips of a spot at once, if they are not that amount already, and its figure with them. */
    private void put(Spot spot, int amount) {
        if (this.chips[spot.ordinal()] != amount) {
            this.chips[spot.ordinal()] = amount;
            this.stage.setChips(spot, amount);
            this.stage.then(() -> this.hud.chips(spot, amount));
        }
    }

    private void moveButton(boolean toHuman) {
        int side = TablePicture.OPPONENT_DEALER;
        if (toHuman) {
            side = TablePicture.HUMAN_DEALER;
        }
        if (this.dealer != side) {
            this.dealer = side;
            this.stage.setDealer(toHuman);
            this.started = true;
        }
    }

    // -- Cues ---------------------------------------------------------------------------------------------------

    /**
     * Lets the stage rest between two things, so that they do not run into
     * each other. Nothing is waited for before the first thing a state
     * shows.
     */
    private void rest(double seconds) {
        if (this.started) {
            this.stage.pause(seconds);
        }
        this.started = true;
    }

    /** Both bets slide into the pot together, if there are any. */
    private void gather() {
        List<Slide> bets = new ArrayList<>();
        for (Spot bet : List.of(Spot.PLAYER_BET, Spot.OPPONENT_BET)) {
            if (this.chips[bet.ordinal()] > 0) {
                bets.add(new Slide(bet, Spot.POT, this.chips[bet.ordinal()]));
            }
        }
        if (!bets.isEmpty()) {
            rest(BEFORE_GATHERING);
            slideTogether(bets, 0.0);
        }
    }

    /** Slides chips from one spot to another; the figures follow as the chips leave and as they arrive. */
    private void slide(Spot from, Spot to, int amount) {
        slideTogether(List.of(new Slide(from, to, amount)), 0.0);
    }

    /**
     * Slides several amounts of chips, each setting out a little after the
     * one before. The figure of the spot the chips leave counts down as they
     * set out, and the figure of the spot they go to counts up when they
     * arrive. An amount a spot does not hold is not slid; what that leaves
     * wrong is put right when the stage is reconciled with the state.
     */
    private void slideTogether(List<Slide> slides, double stagger) {
        List<Slide> possible = new ArrayList<>();
        for (Slide slide : slides) {
            if (slide.amount > 0 && slide.amount <= this.chips[slide.from.ordinal()]) {
                possible.add(slide);
            }
        }
        if (!possible.isEmpty()) {
            this.stage.together(() -> {
                for (int i = 0; i < possible.size(); i++) {
                    Slide slide = possible.get(i);
                    if (i > 0) {
                        this.stage.pause(stagger);
                    }
                    this.chips[slide.from.ordinal()] -= slide.amount;
                    int left = this.chips[slide.from.ordinal()];
                    this.stage.then(() -> this.hud.chips(slide.from, left));
                    this.stage.moveChips(slide.from, slide.to, slide.amount);
                }
                this.stage.pause(Math.max(0.0, StageTiming.CHIPS_SECONDS - stagger * (possible.size() - 1)));
                for (int i = 0; i < possible.size(); i++) {
                    Slide slide = possible.get(i);
                    if (i > 0) {
                        this.stage.pause(stagger);
                    }
                    this.chips[slide.to.ordinal()] += slide.amount;
                    int held = this.chips[slide.to.ordinal()];
                    this.stage.then(() -> this.hud.chips(slide.to, held));
                }
            });
            this.started = true;
        }
    }

    /** Turns cards face up, each starting a little after the one before. */
    private void turn(List<Slot> slots, double stagger) {
        this.stage.together(() -> {
            for (int i = 0; i < slots.size(); i++) {
                if (i > 0) {
                    this.stage.pause(stagger);
                }
                flip(slots.get(i));
            }
        });
        this.started = true;
    }

    /** Deals a card when the table is put down afresh. A card the stage does not know is left out. */
    private void putDown(Slot slot, String cardId) {
        try {
            deal(slot, cardId);
        }
        catch (IllegalArgumentException unknown) {
            forget(slot);
        }
    }

    private void deal(Slot slot, String cardId) {
        this.stage.dealCard(slot, cardId);
        this.cards[slot.ordinal()] = cardId;
        this.faceUp[slot.ordinal()] = false;
    }

    private void flip(Slot slot) {
        this.stage.flipCard(slot);
        this.faceUp[slot.ordinal()] = true;
    }

    private void forget(Slot slot) {
        this.cards[slot.ordinal()] = null;
        this.faceUp[slot.ordinal()] = false;
    }

    private boolean hasCards() {
        boolean any = false;
        for (String card : this.cards) {
            any = any || card != null;
        }
        return any;
    }

    private static Spot stackOf(TableEventView event) {
        Spot stack = Spot.OPPONENT_STACK;
        if (TableState.HUMAN.equals(event.getActor())) {
            stack = Spot.PLAYER_STACK;
        }
        return stack;
    }

    private static Spot betOf(TableEventView event) {
        Spot bet = Spot.OPPONENT_BET;
        if (TableState.HUMAN.equals(event.getActor())) {
            bet = Spot.PLAYER_BET;
        }
        return bet;
    }

    /** An amount of chips to slide from one spot to another. */
    private static final class Slide {
        private final Spot from;
        private final Spot to;
        private final int amount;

        Slide(Spot from, Spot to, int amount) {
            this.from = from;
            this.to = to;
            this.amount = amount;
        }
    }
}
