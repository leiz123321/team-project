package view.stage;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * The table and its timeline: what lies on the felt, and the cues that
 * change it over time.
 *
 * <p>Cues are appended to one timeline and play in order; each call returns
 * immediately. A cue starts when the cue before it has ended; cues appended
 * inside {@link #together} start at the same time. The stage has its own
 * clock, in seconds; whoever shows the stage moves it forward with
 * {@link #advanceTo} (a {@link StagePanel} does that from its timer) and
 * takes the state to draw with {@link #capture}. Every animation is described
 * by the stage time it started at, so a frame is a pure function of the cues
 * and the clock.
 *
 * <p>The stage is meant to be driven from the Swing event thread. It is
 * synchronised internally only so that a rendering thread can capture the
 * state while the event thread appends cues. Callbacks of {@link #then} run
 * on the thread that advances the clock.
 */
public final class Stage {
    /** The nine places a card can lie. */
    public enum Slot {
        COMMUNITY_1, COMMUNITY_2, COMMUNITY_3, COMMUNITY_4, COMMUNITY_5,
        PLAYER_1, PLAYER_2, OPPONENT_1, OPPONENT_2
    }

    /** The five places chips can lie. */
    public enum Spot {
        PLAYER_STACK, OPPONENT_STACK, POT, PLAYER_BET, OPPONENT_BET
    }

    private static final int EVENT_DEAL = 0;
    private static final int EVENT_MOTION_END = 1;
    private static final int EVENT_TURN_UP = 2;
    private static final int EVENT_TURN_DOWN = 3;
    private static final int EVENT_RETURN = 4;
    private static final int EVENT_SET_CHIPS = 5;
    private static final int EVENT_MOVE = 6;
    private static final int EVENT_MOVE_MERGE = 7;
    private static final int EVENT_MOVE_END = 8;
    private static final int EVENT_DEALER = 9;
    private static final int EVENT_HIGHLIGHT = 10;
    private static final int EVENT_DISMISS = 11;
    private static final int EVENT_DISMISS_END = 12;
    private static final int EVENT_CALLBACK = 13;

    /**
     * The order cards are collected in: nearest to the deck first, so that a
     * card on its way back slides over places that are already empty.
     */
    private static final Slot[] COLLECT_ORDER = {
        Slot.COMMUNITY_1, Slot.COMMUNITY_2, Slot.COMMUNITY_3, Slot.COMMUNITY_4, Slot.COMMUNITY_5,
        Slot.PLAYER_1, Slot.PLAYER_2, Slot.OPPONENT_1, Slot.OPPONENT_2,
    };

    private final StagePack pack;
    private final Object lock = new Object();
    private final FrameState model;
    private final PriorityQueue<Event> events = new PriorityQueue<>();
    private final double dissolveSeconds;
    private long sequence;
    private double clock;
    private double cursor;
    private int groupDepth;
    private double groupStart;
    private double groupOffset;
    private double groupEnd;

    // What the table will hold once every cue appended so far has played; cues are checked against it.
    private final String[] plannedCard;
    private final boolean[] plannedUp;
    private final boolean[] plannedApparition;
    private final int[] plannedAmount;

    // What the model holds besides the picture: chips per spot, and how many groups slide toward each spot.
    private final int[] amount;
    private final int[] incoming;
    private final int[] scratchColumns;
    private final int[] scratchRest;

    /**
     * Creates an empty stage over a pack.
     *
     * @param pack the asset pack
     */
    public Stage(StagePack pack) {
        this.pack = pack;
        this.model = new FrameState(pack);
        this.dissolveSeconds = pack.manifest().number("apparition.dissolve");
        int slots = pack.slotCount();
        int spots = pack.spotCount();
        if (slots != Slot.values().length || spots != Spot.values().length) {
            throw new IllegalStateException("the pack does not have the slots and spots of the game");
        }
        this.plannedCard = new String[slots];
        this.plannedUp = new boolean[slots];
        this.plannedApparition = new boolean[slots];
        this.plannedAmount = new int[spots];
        this.amount = new int[spots];
        this.incoming = new int[spots];
        this.scratchColumns = new int[pack.columnCount()];
        this.scratchRest = new int[pack.columnCount()];
    }

    /**
     * Creates an empty stage over the pack that ships with the game.
     *
     * @return the stage
     */
    public static Stage load() {
        return new Stage(StagePack.load());
    }

    // -- Cues -----------------------------------------------------------------

    /**
     * Deals a card: it slides face down from the deck to its slot.
     *
     * @param slot an empty slot
     * @param cardId the card, for example {@code 10S}, or {@link StagePack#BACK}
     *        for a card whose face is not known yet
     */
    public void dealCard(Slot slot, String cardId) {
        synchronized (this.lock) {
            int index = slot.ordinal();
            if (!StagePack.BACK.equals(cardId) && !this.pack.isFace(cardId)) {
                throw new IllegalArgumentException("not a card: " + cardId);
            }
            if (this.plannedCard[index] != null) {
                throw new IllegalStateException(slot + " already holds a card");
            }
            this.plannedCard[index] = cardId;
            this.plannedUp[index] = false;
            this.pack.prefetch(index, cardId);
            double start = cueStart();
            add(new Event(start, EVENT_DEAL, index, cardId, StageTiming.DEAL_SECONDS));
            add(new Event(start + StageTiming.DEAL_SECONDS, EVENT_MOTION_END, index));
            cueEnd(start + StageTiming.DEAL_SECONDS);
        }
    }

    /**
     * Turns a card face up; its apparition rises when it has landed.
     *
     * @param slot a slot that holds a face-down card whose face is known
     */
    public void flipCard(Slot slot) {
        synchronized (this.lock) {
            int index = slot.ordinal();
            if (this.plannedCard[index] == null) {
                throw new IllegalStateException(slot + " holds no card");
            }
            if (!this.pack.isFace(this.plannedCard[index])) {
                throw new IllegalStateException("the card in " + slot + " has no known face; use revealCard");
            }
            turnUp(slot, null);
        }
    }

    /**
     * Sets the face of a card that was dealt as a back, then turns it face up.
     *
     * @param slot a slot that holds a face-down card
     * @param cardId the card it turns out to be
     */
    public void revealCard(Slot slot, String cardId) {
        synchronized (this.lock) {
            int index = slot.ordinal();
            if (this.plannedCard[index] == null) {
                throw new IllegalStateException(slot + " holds no card");
            }
            if (!this.pack.isFace(cardId)) {
                throw new IllegalArgumentException("not a card face: " + cardId);
            }
            this.plannedCard[index] = cardId;
            this.pack.prefetch(index, cardId);
            turnUp(slot, cardId);
        }
    }

    private void turnUp(Slot slot, String cardId) {
        int index = slot.ordinal();
        if (this.plannedUp[index]) {
            throw new IllegalStateException("the card in " + slot + " is already face up");
        }
        this.plannedUp[index] = true;
        this.plannedApparition[index] = true;
        double start = cueStart();
        add(new Event(start, EVENT_TURN_UP, index, cardId, StageTiming.FLIP_SECONDS));
        add(new Event(start + StageTiming.FLIP_SECONDS, EVENT_MOTION_END, index));
        cueEnd(start + StageTiming.FLIP_SECONDS);
    }

    /**
     * Sets the chips of a spot at once.
     *
     * @param spot the spot
     * @param amount the amount of chips, 0 or more
     */
    public void setChips(Spot spot, int amount) {
        synchronized (this.lock) {
            if (amount < 0) {
                throw new IllegalArgumentException("a spot cannot hold a negative amount: " + amount);
            }
            this.plannedAmount[spot.ordinal()] = amount;
            double start = cueStart();
            add(new Event(start, EVENT_SET_CHIPS, spot.ordinal(), amount));
            cueEnd(start);
        }
    }

    /**
     * Slides an amount of chips from one spot to another.
     *
     * @param from the spot the chips leave
     * @param to the spot they slide to
     * @param amount the amount, at most what the first spot holds
     */
    public void moveChips(Spot from, Spot to, int amount) {
        synchronized (this.lock) {
            if (amount < 0 || amount > this.plannedAmount[from.ordinal()]) {
                throw new IllegalArgumentException("cannot move " + amount + " from " + from + ", which holds "
                        + this.plannedAmount[from.ordinal()]);
            }
            if (amount == 0 || from == to) {
                return;
            }
            this.plannedAmount[from.ordinal()] -= amount;
            this.plannedAmount[to.ordinal()] += amount;
            Move move = new Move(from.ordinal(), to.ordinal(), amount, this.pack.columnCount());
            this.pack.breakdown(amount, move.columns);
            double start = cueStart();
            double duration = StageTiming.CHIPS_SECONDS;
            add(new Event(start, EVENT_MOVE, move));
            add(new Event(start + StageTiming.MOVE_MERGE_START * duration, EVENT_MOVE_MERGE, move));
            add(new Event(start + duration, EVENT_MOVE_END, move));
            cueEnd(start + duration);
        }
    }

    /**
     * Moves the dealer button; it dissolves from one seat to the other.
     *
     * @param human true for the human's seat, false for the opponent's
     */
    public void setDealer(boolean human) {
        synchronized (this.lock) {
            double start = cueStart();
            add(new Event(start, EVENT_DEALER, human ? FrameState.DEALER_HUMAN : FrameState.DEALER_OPPONENT));
            cueEnd(start + StageTiming.DEALER_SECONDS);
        }
    }

    /**
     * Highlights the winners: their apparitions brighten, the others sink back.
     *
     * @param winners the slots of the winning cards; an empty set clears the highlight
     */
    public void highlight(Set<Slot> winners) {
        synchronized (this.lock) {
            int mask = 0;
            if (winners != null) {
                for (Slot slot : winners) {
                    mask |= 1 << slot.ordinal();
                }
            }
            double start = cueStart();
            add(new Event(start, EVENT_HIGHLIGHT, mask));
            cueEnd(start + StageTiming.HIGHLIGHT_SECONDS);
        }
    }

    /** Makes all apparitions dissolve. */
    public void dismissApparitions() {
        synchronized (this.lock) {
            double start = cueStart();
            cueEnd(dismiss(start));
        }
    }

    private double dismiss(double start) {
        Arrays.fill(this.plannedApparition, false);
        add(new Event(start, EVENT_DISMISS, 0));
        add(new Event(start + this.dissolveSeconds, EVENT_DISMISS_END, 0));
        return start + this.dissolveSeconds;
    }

    /**
     * Collects the cards: apparitions that still stand dissolve, face-up
     * cards turn face down, and all cards slide back to the deck one shortly
     * after the other. The table ends without cards; chips and the dealer
     * button stay.
     */
    public void collectCards() {
        synchronized (this.lock) {
            double start = cueStart();
            double end = start;
            boolean standing = false;
            for (boolean apparition : this.plannedApparition) {
                standing |= apparition;
            }
            if (standing) {
                start = dismiss(start);
                end = start;
            }
            int order = 0;
            for (Slot slot : COLLECT_ORDER) {
                int index = slot.ordinal();
                if (this.plannedCard[index] == null) {
                    continue;
                }
                double at = start + order * StageTiming.COLLECT_STAGGER_SECONDS;
                order++;
                if (this.plannedUp[index]) {
                    add(new Event(at, EVENT_TURN_DOWN, index, null, StageTiming.TURN_DOWN_SECONDS));
                    at += StageTiming.TURN_DOWN_SECONDS;
                    add(new Event(at, EVENT_MOTION_END, index));
                    at += StageTiming.COLLECT_REST_SECONDS;
                }
                add(new Event(at, EVENT_RETURN, index, null, StageTiming.RETURN_SECONDS));
                at += StageTiming.RETURN_SECONDS;
                add(new Event(at, EVENT_MOTION_END, index));
                end = Math.max(end, at);
                this.plannedCard[index] = null;
                this.plannedUp[index] = false;
            }
            cueEnd(end);
        }
    }

    /**
     * Lets the timeline rest. Inside {@link #together} it instead delays the
     * cues appended after it, so that they start a little later than the
     * ones before.
     *
     * @param seconds how long, 0 or more
     */
    public void pause(double seconds) {
        synchronized (this.lock) {
            if (seconds < 0 || Double.isNaN(seconds)) {
                throw new IllegalArgumentException("a pause cannot be negative: " + seconds);
            }
            if (this.groupDepth > 0) {
                this.groupOffset += seconds;
                this.groupEnd = Math.max(this.groupEnd, this.groupStart + this.groupOffset);
            }
            else {
                this.cursor = Math.max(this.cursor, this.clock) + seconds;
            }
        }
    }

    /**
     * Appends cues that play at the same time; the timeline goes on when the
     * longest of them has ended.
     *
     * @param cues appends the cues; it is run at once, inside this call
     */
    public void together(Runnable cues) {
        synchronized (this.lock) {
            if (this.groupDepth == 0) {
                this.cursor = Math.max(this.cursor, this.clock);
                this.groupStart = this.cursor;
                this.groupOffset = 0;
                this.groupEnd = this.cursor;
            }
            this.groupDepth++;
            try {
                cues.run();
            }
            finally {
                this.groupDepth--;
                if (this.groupDepth == 0) {
                    this.cursor = this.groupEnd;
                }
            }
        }
    }

    /**
     * Runs a callback when the timeline reaches this point.
     *
     * @param callback the callback; it runs on the thread that advances the
     *        clock, which is the Swing event thread under a {@link StagePanel}
     */
    public void then(Runnable callback) {
        synchronized (this.lock) {
            add(new Event(cueStart(), EVENT_CALLBACK, callback));
        }
    }

    /** Drops the timeline (callbacks that have not run are dropped too) and empties the table at once. */
    public void clear() {
        synchronized (this.lock) {
            this.events.clear();
            this.model.clear();
            this.cursor = this.clock;
            this.groupDepth = 0;
            Arrays.fill(this.plannedCard, null);
            Arrays.fill(this.plannedUp, false);
            Arrays.fill(this.plannedApparition, false);
            Arrays.fill(this.plannedAmount, 0);
            Arrays.fill(this.amount, 0);
            Arrays.fill(this.incoming, 0);
        }
    }

    /**
     * Whether the timeline has played out: no cue is waiting or playing.
     * Apparitions that are still rising do not count.
     *
     * @return true if idle
     */
    public boolean isIdle() {
        synchronized (this.lock) {
            return this.events.isEmpty() && this.clock >= this.cursor;
        }
    }

    /**
     * Where a slot's card lies in the frame, for HUD labels.
     *
     * @param slot the slot
     * @return the bounding box of the card's top side, in stage pixels
     */
    public Rectangle2D slotBounds(Slot slot) {
        double[] bounds = this.pack.slot(slot.ordinal()).bounds();
        return new Rectangle2D.Double(bounds[0], bounds[1], bounds[2], bounds[3]);
    }

    /**
     * Where a spot's chips stand in the frame, for HUD figures.
     *
     * @param spot the spot
     * @return the origin of the spot on the felt, in stage pixels
     */
    public Point2D spotAnchor(Spot spot) {
        double[] anchor = this.pack.spot(spot.ordinal()).anchor();
        return new Point2D.Double(anchor[0], anchor[1]);
    }

    // -- Clock and state ------------------------------------------------------

    /**
     * The stage clock.
     *
     * @return the time in seconds
     */
    public double clock() {
        synchronized (this.lock) {
            return this.clock;
        }
    }

    /**
     * Moves the stage clock forward and plays every cue that is due.
     * Callbacks of {@link #then} run inside this call, in timeline order.
     *
     * @param time the new stage time in seconds; a time before the current clock is ignored
     */
    public void advanceTo(double time) {
        while (true) {
            Runnable callback;
            synchronized (this.lock) {
                Event event = this.events.peek();
                if (event == null || event.time > time) {
                    this.clock = Math.max(this.clock, time);
                    return;
                }
                this.events.poll();
                // Cues appended by a callback start where the timeline is, not where the frame is.
                this.clock = Math.max(this.clock, event.time);
                callback = apply(event);
            }
            if (callback != null) {
                callback.run();
            }
        }
    }

    /**
     * Copies what is on the table now into a frame state, with the stage clock.
     *
     * @param into receives the state
     */
    public void capture(FrameState into) {
        synchronized (this.lock) {
            into.copyFrom(this.model);
            into.setClock(this.clock);
        }
    }

    /**
     * The pack this stage shows.
     *
     * @return the pack
     */
    public StagePack pack() {
        return this.pack;
    }

    // -- Timeline -------------------------------------------------------------

    private double cueStart() {
        if (this.groupDepth > 0) {
            return this.groupStart + this.groupOffset;
        }
        this.cursor = Math.max(this.cursor, this.clock);
        return this.cursor;
    }

    private void cueEnd(double end) {
        if (this.groupDepth > 0) {
            this.groupEnd = Math.max(this.groupEnd, end);
        }
        else {
            this.cursor = end;
        }
    }

    private void add(Event event) {
        event.order = this.sequence++;
        this.events.add(event);
    }

    /** Applies an event to the model at the event's time; returns a callback to run outside the lock. */
    private Runnable apply(Event event) {
        double time = event.time;
        int index = event.first;
        switch (event.kind) {
            case EVENT_DEAL:
                this.model.setCard(index, event.text, false);
                this.model.startMotion(index, FrameState.MOTION_DEAL, time, event.duration);
                break;
            case EVENT_TURN_UP:
                if (event.text != null) {
                    this.model.setFace(index, event.text);
                }
                this.model.startMotion(index, FrameState.MOTION_TURN_UP, time, event.duration);
                break;
            case EVENT_TURN_DOWN:
                this.model.removeApparition(index);
                this.model.startMotion(index, FrameState.MOTION_TURN_DOWN, time, event.duration);
                break;
            case EVENT_RETURN:
                this.model.startMotion(index, FrameState.MOTION_RETURN, time, event.duration);
                break;
            case EVENT_MOTION_END:
                endMotion(index, time);
                break;
            case EVENT_SET_CHIPS:
                this.amount[index] = event.second;
                this.pack.breakdown(event.second, this.scratchColumns);
                this.model.setColumns(index, this.scratchColumns);
                break;
            case EVENT_MOVE:
                beginMove(event.move, time);
                break;
            case EVENT_MOVE_MERGE:
                mergeMove(event.move, time);
                break;
            case EVENT_MOVE_END:
                endMove(event.move);
                break;
            case EVENT_DEALER:
                this.model.changeDealer(index, time);
                break;
            case EVENT_HIGHLIGHT:
                for (int slot = 0; slot < this.model.slotCount(); slot++) {
                    double target = index == 0 ? 0 : (index & (1 << slot)) != 0 ? 1 : -1;
                    this.model.setHighlight(slot, this.model.highlightAt(slot, time), target, time);
                }
                break;
            case EVENT_DISMISS:
                for (int slot = 0; slot < this.model.slotCount(); slot++) {
                    this.model.dissolveApparitionAt(slot, time);
                }
                break;
            case EVENT_DISMISS_END:
                for (int slot = 0; slot < this.model.slotCount(); slot++) {
                    if (!Double.isNaN(this.model.dissolveStart(slot))) {
                        this.model.removeApparition(slot);
                    }
                    this.model.setHighlight(slot, 0, 0, FrameState.LONG_AGO);
                }
                break;
            default:
                return event.callback;
        }
        return null;
    }

    private void endMotion(int slot, double time) {
        switch (this.model.motion(slot)) {
            case FrameState.MOTION_TURN_UP:
                this.model.setFaceUp(slot, true);
                if (this.pack.isFace(this.model.card(slot))) {
                    this.model.raiseApparitionAt(slot, time + StageTiming.RISE_DELAY_SECONDS);
                }
                this.model.endMotion(slot);
                break;
            case FrameState.MOTION_TURN_DOWN:
                this.model.setFaceUp(slot, false);
                this.model.endMotion(slot);
                break;
            case FrameState.MOTION_RETURN:
                this.model.setCard(slot, null, false);
                break;
            default:
                this.model.endMotion(slot);
                break;
        }
    }

    /**
     * A group of chips leaves a spot. If the group is exactly what the spot
     * showed, the spot simply empties and the group starts in its place;
     * otherwise the spot dissolves to what remains while the group fades in.
     */
    private void beginMove(Move move, double time) {
        int columns = this.pack.columnCount();
        boolean exact = !this.model.columnsChanging(move.from, time);
        for (int column = 0; column < columns && exact; column++) {
            exact = this.model.column(move.from, column) == move.columns[column];
        }
        this.amount[move.from] -= move.amount;
        this.pack.breakdown(this.amount[move.from], this.scratchRest);
        if (exact) {
            this.model.setColumns(move.from, this.scratchRest);
        }
        else {
            this.model.changeColumns(move.from, this.scratchRest, time,
                    time + StageTiming.MOVE_LEAVE_END * StageTiming.CHIPS_SECONDS);
        }
        move.start = time;
        move.handle = this.model.startMove(move.from, move.to, move.columns, time, StageTiming.CHIPS_SECONDS, !exact);
        this.incoming[move.to]++;
        if (move.handle < 0) {
            // More groups than the stage can slide at once: this one arrives at once.
            arrive(move);
            this.incoming[move.to]--;
            move.done = true;
        }
    }

    /**
     * A group nears its goal. If chips lie there already, or another group
     * is on its way there too, the goal dissolves to the new total while the
     * group fades out; a group that arrives at an empty spot simply becomes
     * the spot's chips when it stops.
     */
    private void mergeMove(Move move, double time) {
        if (move.done) {
            return;
        }
        boolean alone = this.amount[move.to] == 0 && this.incoming[move.to] == 1
                && !this.model.columnsChanging(move.to, time);
        if (!alone) {
            this.amount[move.to] += move.amount;
            this.pack.breakdown(this.amount[move.to], this.scratchColumns);
            this.model.changeColumns(move.to, this.scratchColumns, time,
                    move.start + StageTiming.MOVE_MERGE_END * StageTiming.CHIPS_SECONDS);
            this.model.fadeOutMove(move.handle);
            move.merged = true;
        }
    }

    private void endMove(Move move) {
        if (move.done) {
            return;
        }
        if (!move.merged) {
            arrive(move);
        }
        this.incoming[move.to]--;
        this.model.endMove(move.handle);
        move.done = true;
    }

    private void arrive(Move move) {
        this.amount[move.to] += move.amount;
        this.pack.breakdown(this.amount[move.to], this.scratchColumns);
        this.model.setColumns(move.to, this.scratchColumns);
    }

    /** A group of chips on its way from one spot to another. */
    private static final class Move {
        private final int from;
        private final int to;
        private final int amount;
        private final int[] columns;
        private double start;
        private int handle = -1;
        private boolean merged;
        private boolean done;

        Move(int from, int to, int amount, int columnCount) {
            this.from = from;
            this.to = to;
            this.amount = amount;
            this.columns = new int[columnCount];
        }
    }

    /** One change of the model at one moment of the timeline. */
    private static final class Event implements Comparable<Event> {
        private final double time;
        private final int kind;
        private final int first;
        private final int second;
        private final String text;
        private final double duration;
        private final Move move;
        private final Runnable callback;
        private long order;

        Event(double time, int kind, int first) {
            this(time, kind, first, 0, null, 0, null, null);
        }

        Event(double time, int kind, int first, int second) {
            this(time, kind, first, second, null, 0, null, null);
        }

        Event(double time, int kind, int first, String text, double duration) {
            this(time, kind, first, 0, text, duration, null, null);
        }

        Event(double time, int kind, Move move) {
            this(time, kind, 0, 0, null, 0, move, null);
        }

        Event(double time, int kind, Runnable callback) {
            this(time, kind, 0, 0, null, 0, null, callback);
        }

        private Event(double time, int kind, int first, int second, String text, double duration, Move move,
                      Runnable callback) {
            this.time = time;
            this.kind = kind;
            this.first = first;
            this.second = second;
            this.text = text;
            this.duration = duration;
            this.move = move;
            this.callback = callback;
        }

        @Override
        public int compareTo(Event other) {
            int byTime = Double.compare(this.time, other.time);
            return byTime != 0 ? byTime : Long.compare(this.order, other.order);
        }
    }
}
