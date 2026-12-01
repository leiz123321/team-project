package view;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;

import javax.swing.Timer;

import interface_adapter.ViewManagerModel;
import interface_adapter.opponent_action.OpponentActionController;
import interface_adapter.player_action.PlayerActionController;
import interface_adapter.start_hand.StartHandController;
import interface_adapter.table.TableEventView;
import interface_adapter.table.TableState;
import interface_adapter.table.TableViewModel;
import view.stage.Stage;
import view.stage.Stage.Spot;
import view.stage.StagePanel;
import view.ui.Backdrop;
import view.ui.Canvas;
import view.ui.Control;
import view.ui.Palette;
import view.ui.Plaque;
import view.ui.Screen;
import view.ui.TextLink;
import view.ui.Type;
import view.ui.Viewport;

/**
 * The game screen: the table, drawn by the stage, with the game on it.
 *
 * <p>The stage's panel fills the screen and shows the picture; everything
 * that is written or pressed is painted over it by this screen, at the
 * resolution of the display, through the panel's hook. What is written is
 * the {@link TableHud}; what moves on the stage is decided by the
 * {@link TableDirector}; the controls on the near rail are this screen's.
 *
 * <p>How the screen behaves:
 * <ul>
 *   <li>Every new state of the {@link TableViewModel} is applied on the
 *       Swing event thread, in the order of the revisions. Its events become
 *       cues on the stage, and the stage is then made to agree with the
 *       state.</li>
 *   <li>The controls answer only when the stage has played everything, it is
 *       the human's turn, and no request is on its way: FOLD (F), CHECK or
 *       CALL (C), BET or RAISE (B or R), which opens the
 *       {@link AmountControl}; there, the word BET or RAISE (Enter) places
 *       the amount and BACK (Esc) returns to the three plaques. When a hand
 *       is over, NEXT HAND (Enter or Space); when the match is over, NEW
 *       MATCH.</li>
 *   <li>When it is the opponent's turn and the stage has played everything,
 *       the mark that the opponent is thinking comes up, a short beat
 *       passes, and the opponent's use case is called.</li>
 *   <li>Every call to a controller goes through the {@link UseCaseQueue}, so
 *       two use cases of the game never run at once and none runs on the
 *       event thread; while one is on its way no other is sent.</li>
 *   <li>Coming on show, the screen puts the table down as the state has it,
 *       at once, and deals a hand if none is being played. Going back to
 *       the menu (Esc) leaves the hand as it is.</li>
 *   <li>O shows and hides the human's chance of winning.</li>
 * </ul>
 *
 * <p>In a window the stage keeps its own time. A tool or a test that has no
 * window moves that time by hand with {@link #advance}, and paints the
 * screen as it then is.
 */
public class GameTableView extends Screen {
    private static final long serialVersionUID = 1L;

    private static final String MENU = "‹  MENU";
    private static final String FOLD = "FOLD";
    private static final String CHECK = "CHECK";
    private static final String CALL = "CALL  ";
    private static final String BET = "BET";
    private static final String RAISE = "RAISE";
    private static final String NEXT_HAND = "NEXT HAND";
    private static final String NEW_MATCH = "NEW MATCH";
    private static final String FOLD_KEY = "F";
    private static final String CALL_KEY = "C";
    private static final String BET_KEY = "B";
    private static final String RAISE_KEY = "R";
    private static final String ENTER_KEY = "enter";
    private static final String NO_ANSWER = "The table did not answer. Try again.";

    private static final double MENU_LEFT = 56.0;
    private static final double MENU_BASELINE = 58.0;
    private static final double MENU_ALPHA = 0.7;
    private static final double RAIL_Y = 1016.0;
    private static final double FOLD_X = 660.0;
    private static final double MIDDLE_X = 960.0;
    private static final double WAGER_X = 1260.0;
    private static final double MIDDLE_WIDTH = 260.0;
    private static final double NEXT_WIDTH = 300.0;
    private static final double SEPARATOR_RADIUS = 3.2;
    private static final double SEPARATOR_ALPHA = 0.7;

    private static final int TICK_MILLIS = 33;
    private static final int WARM_UP_MILLIS = 5000;
    private static final double NANOS_PER_SECOND = 1e9;
    private static final double LONGEST_TICK = 0.25;
    private static final double SHORTEST_BEAT = 0.5;
    private static final double BEAT_SPREAD = 0.4;
    private static final double GOLDEN = 0.6180339887;
    private static final int BIG_STEP = 5;
    private static final int MOST_REFUSALS = 3;
    private static final long NEVER = -1L;

    /** What the request that is on its way asks for. */
    private enum Request {
        /** No request of this screen is on its way. */
        NONE,

        /** A hand to be dealt. */
        DEAL,

        /** An action of the human to be played. */
        ACTION,

        /** The opponent to take its turn. */
        OPPONENT
    }

    private final TableViewModel tableViewModel;
    private final ViewManagerModel viewManagerModel;
    private final StartHandController startHandController;
    private final PlayerActionController playerActionController;
    private final OpponentActionController opponentActionController;
    private final UseCaseQueue useCases;

    private final transient Stage stage;
    private final StagePanel panel;
    private final transient StageStill still;
    private final transient TableHud hud;
    private final transient TableDirector director;
    private final transient AmountControl amount;
    private final TextLink menu;
    private final Plaque fold;
    private final Plaque checkOrCall;
    private final Plaque bet;
    private final Plaque raise;
    private final Plaque nextHand;
    private final Plaque newMatch;
    private final Timer ticker;

    private transient TableState table;
    private Request asked = Request.NONE;
    private boolean showing;
    private boolean wantsHand;
    private boolean raising;
    private int inFlight;
    private int answers;
    private int refusals;
    private int bigBlind;
    private long askedAt = NEVER;
    private long lastTick;

    /**
     * Creates the game screen.
     *
     * @param tableViewModel the state of the table
     * @param viewManagerModel says which screen is on show
     * @param startHandController starts a hand or a new match
     * @param playerActionController takes the human's betting action
     * @param opponentActionController lets the computer opponent take its turn
     * @param useCases where the calls to the controllers are sent
     */
    public GameTableView(TableViewModel tableViewModel, ViewManagerModel viewManagerModel,
                         StartHandController startHandController, PlayerActionController playerActionController,
                         OpponentActionController opponentActionController, UseCaseQueue useCases) {
        super(TableViewModel.VIEW_NAME, Backdrop.DIMMED);
        this.tableViewModel = tableViewModel;
        this.viewManagerModel = viewManagerModel;
        this.startHandController = startHandController;
        this.playerActionController = playerActionController;
        this.opponentActionController = opponentActionController;
        this.useCases = useCases;
        this.table = tableViewModel.getState();

        // The stage, the panel that shows it in a window, and the still that stands in for the panel without one.
        // Both draw with the compositor as the engine sets it up; an apparition renderer that has to be installed
        // by hand would be installed here and in StageStill.
        this.stage = Stage.load();
        this.hud = new TableHud(this.stage);
        this.director = new TableDirector(this.stage, this.hud);
        this.still = new StageStill(this.stage);
        this.panel = new StagePanel(this.stage);
        this.panel.setHud((graphics, shown) -> paintForeground(graphics));
        setLayout(null);
        add(this.panel);
        this.ticker = new Timer(TICK_MILLIS, event -> tick());
        this.ticker.setCoalesce(true);

        this.menu = addControl(new TextLink(animator(), MENU, Type.TOP_LINE, MENU_LEFT, MENU_BASELINE, Canvas.LEFT,
                MENU_ALPHA, this::leave));
        this.fold = addControl(new Plaque(animator(), FOLD, FOLD_KEY, FOLD_X, RAIL_Y, Plaque.STANDARD_WIDTH,
                () -> send(Request.ACTION, this.playerActionController::fold)));
        this.checkOrCall = addControl(new Plaque(animator(), CHECK, CALL_KEY, MIDDLE_X, RAIL_Y, MIDDLE_WIDTH,
                this::checkOrCall));
        this.bet = addControl(new Plaque(animator(), BET, BET_KEY, WAGER_X, RAIL_Y, Plaque.STANDARD_WIDTH,
                this::openAmount));
        this.raise = addControl(new Plaque(animator(), RAISE, RAISE_KEY, WAGER_X, RAIL_Y, Plaque.STANDARD_WIDTH,
                this::openAmount));
        this.nextHand = addControl(new Plaque(animator(), NEXT_HAND, ENTER_KEY, MIDDLE_X, RAIL_Y, NEXT_WIDTH,
                () -> send(Request.DEAL, () -> this.startHandController.execute(false))));
        this.newMatch = addControl(new Plaque(animator(), NEW_MATCH, ENTER_KEY, MIDDLE_X, RAIL_Y, NEXT_WIDTH,
                () -> send(Request.DEAL, () -> this.startHandController.execute(true))));
        this.amount = new AmountControl(animator(), this::confirmAmount, this::closeAmount);
        for (Control part : this.amount.controls()) {
            addControl(part);
        }
        bindKeys();
        refresh();

        tableViewModel.addPropertyChangeListener(event -> {
            Object published = event.getNewValue();
            if (published instanceof TableState) {
                runOnEventThread(() -> receive((TableState) published));
            }
        });
    }

    // -- Coming and going -----------------------------------------------------------------------------------------

    /**
     * Puts the table down as the state has it, at once, and deals a hand if
     * none is being played.
     */
    @Override
    public void onShow() {
        this.showing = true;
        this.table = this.tableViewModel.getState();
        this.askedAt = NEVER;
        this.refusals = 0;
        this.amount.close();
        this.director.restore(this.table);
        this.wantsHand = !this.table.isHandInProgress();
        settled();
    }

    /**
     * Leaves the hand as it is. Nothing is asked of the game while the table
     * is not on show.
     */
    @Override
    public void onHide() {
        super.onHide();
        this.showing = false;
        this.amount.close();
        this.hud.thinking(false);
        this.still.close();
        refresh();
    }

    /**
     * Starts this screen's share of the stage's time when the screen is put
     * in a window.
     */
    @Override
    public void addNotify() {
        super.addNotify();
        this.lastTick = System.nanoTime();
        this.ticker.start();
    }

    /**
     * Stops the stage's time when the screen is taken out of its window.
     */
    @Override
    public void removeNotify() {
        this.ticker.stop();
        super.removeNotify();
    }

    /**
     * Keeps the stage's panel as large as the screen.
     */
    @Override
    public void setBounds(int x, int y, int width, int height) {
        super.setBounds(x, y, width, height);
        this.panel.setBounds(0, 0, width, height);
    }

    /**
     * Lets the stage draw its first frames before this screen is first put
     * on show, so that the table has its picture the moment the screen
     * arrives; without this the panel is black until the compositor has
     * read the table's layers, which takes a moment the first time. The
     * program calls this once, when its window is built. A tool that paints
     * the screen without a window does not need it.
     */
    public void warmUp() {
        this.panel.start();
        Timer rest = new Timer(WARM_UP_MILLIS, event -> {
            if (!this.panel.isDisplayable()) {
                this.panel.stop();
            }
        });
        rest.setRepeats(false);
        rest.start();
    }

    // -- For tools and tests ----------------------------------------------------------------------------------------

    /**
     * Moves the clock of the stage forward by hand, for a tool or a test
     * that has no window: cues that are due play, and whatever they bring
     * about happens. In a window the clock moves by itself.
     *
     * @param seconds how far to move the clock
     */
    public void advance(double seconds) {
        this.stage.advanceTo(this.stage.clock() + seconds);
        repaint();
    }

    /**
     * Returns whether the screen has come to rest: the stage has played
     * everything and no request is on its way to the game.
     */
    public boolean isSettled() {
        return this.inFlight == 0 && this.stage.isIdle();
    }

    /**
     * Returns the stage the table is drawn on.
     */
    public Stage getStage() {
        return this.stage;
    }

    /**
     * Says how the picture on the stage differs from the picture the state
     * of the table calls for: which card lies in which slot and which way
     * up, how the chips are stacked at each spot, and where the button is.
     * It is meant to be asked when the screen has settled.
     *
     * @return an empty text if the stage shows the state, and otherwise both
     *         pictures in words
     */
    public String describeDrift() {
        TablePicture wanted = TablePicture.of(this.table, this.stage.pack());
        TablePicture shown = TablePicture.shownOn(this.stage);
        String drift = "";
        if (!wanted.equals(shown)) {
            drift = "the state calls for [" + wanted + "] but the stage shows [" + shown + "]";
        }
        return drift;
    }

    /**
     * Returns the amount the figure beside a spot shows, or is counting to.
     *
     * @param spot the spot
     * @return the amount
     */
    public int getFigure(Spot spot) {
        return this.hud.amountAt(spot);
    }

    public boolean isFoldEnabled() {
        return this.fold.isVisible() && this.fold.isEnabled();
    }

    public boolean isCheckOrCallEnabled() {
        return this.checkOrCall.isVisible() && this.checkOrCall.isEnabled();
    }

    /**
     * Returns what the middle plaque says: "CHECK", or "CALL" and the
     * amount.
     */
    public String getCheckOrCallLabel() {
        return this.checkOrCall.getLabel();
    }

    /**
     * Returns whether the plaque that opens the amount control answers.
     */
    public boolean isWagerEnabled() {
        return wagerPlaque().isVisible() && wagerPlaque().isEnabled();
    }

    /**
     * Returns what the plaque that opens the amount control says: "BET" or
     * "RAISE".
     */
    public String getWagerLabel() {
        return wagerPlaque().getLabel();
    }

    public boolean isNextHandEnabled() {
        return this.nextHand.isVisible() && this.nextHand.isEnabled();
    }

    public boolean isNewMatchEnabled() {
        return this.newMatch.isVisible() && this.newMatch.isEnabled();
    }

    public boolean isAmountOpen() {
        return this.amount.isOpen();
    }

    /**
     * Returns the amount the amount control is set to.
     */
    public int getAmount() {
        return this.amount.getAmount();
    }

    /**
     * Returns whether the mark that the opponent is thinking is on show.
     */
    public boolean isOpponentThinking() {
        return this.hud.isThinking();
    }

    /**
     * Returns the sentence the caption shows.
     */
    public String getCaption() {
        return this.hud.getCaption();
    }

    /**
     * Returns how the hand came out as it is written when the hand is over,
     * or an empty text while that is not on show.
     */
    public String getResult() {
        String result = "";
        if (this.hud.showsResult()) {
            result = this.hud.getResult();
        }
        return result;
    }

    public double[] foldPoint() {
        return new double[] {FOLD_X, RAIL_Y};
    }

    /**
     * Returns the middle of the rail, where CHECK or CALL is, and NEXT HAND
     * or NEW MATCH when a hand is over.
     */
    public double[] middlePoint() {
        return new double[] {MIDDLE_X, RAIL_Y};
    }

    public double[] wagerPoint() {
        return new double[] {WAGER_X, RAIL_Y};
    }

    public double[] menuPoint() {
        return new double[] {this.menu.centreX(), this.menu.centreY()};
    }

    /**
     * Returns where on the rail of the amount control the stop nearest to an
     * amount is.
     *
     * @param ofAmount the amount
     * @return the point in design units
     */
    public double[] amountRailPoint(int ofAmount) {
        return this.amount.railPoint(ofAmount);
    }

    /**
     * Returns the amount of the stop of the rail nearest to an amount.
     *
     * @param ofAmount the amount
     * @return an amount a click on the rail can set
     */
    public int amountStopNear(int ofAmount) {
        return this.amount.stopNear(ofAmount);
    }

    /**
     * Returns where a quick pick of the amount control is, or null if the
     * pick is not on show.
     *
     * @param pick 0 for MIN, 1 for ½ POT, 2 for POT, 3 for ALL IN
     * @return the point in design units
     */
    public double[] amountPickPoint(int pick) {
        double[] point = null;
        if (this.amount.offers(pick)) {
            point = this.amount.pickPoint(pick);
        }
        return point;
    }

    /**
     * Returns the amount a quick pick of the amount control stands for.
     *
     * @param pick 0 for MIN, 1 for ½ POT, 2 for POT, 3 for ALL IN
     * @return the amount
     */
    public int amountOfPick(int pick) {
        return this.amount.amountOf(pick);
    }

    /**
     * Returns the word of the amount control that confirms the amount when
     * it is clicked: "BET" or "RAISE".
     */
    public String getAmountConfirmLabel() {
        return this.amount.confirmWord();
    }

    /**
     * Returns where the word of the amount control that confirms the amount
     * is, as the control was last laid out. The word answers only while the
     * control is open.
     *
     * @return the point in design units
     */
    public double[] amountConfirmPoint() {
        return this.amount.confirmPoint();
    }

    /**
     * Returns where the word BACK of the amount control is, which closes the
     * control, as the control was last laid out. The word answers only while
     * the control is open.
     *
     * @return the point in design units
     */
    public double[] amountBackPoint() {
        return this.amount.backPoint();
    }

    TableHud hud() {
        return this.hud;
    }

    // -- Painting -------------------------------------------------------------------------------------------------

    /**
     * In a window the stage's panel paints the picture and, through its
     * hook, everything over it. Without a window the panel has no picture;
     * the stage is then rendered here, as it is at this moment.
     */
    @Override
    protected void paintChildren(Graphics graphics) {
        if (this.panel.isDisplayable()) {
            super.paintChildren(graphics);
        }
        else {
            Viewport viewport = new Viewport(getWidth(), getHeight());
            Rectangle2D frame = new Rectangle2D.Double(-viewport.toDesignX(0.0) * viewport.getScale(),
                    -viewport.toDesignY(0.0) * viewport.getScale(), Viewport.DESIGN_WIDTH * viewport.getScale(),
                    Viewport.DESIGN_HEIGHT * viewport.getScale());
            Graphics2D context = (Graphics2D) graphics.create();
            try {
                this.still.paint(context, frame, getWidth(), getHeight());
                paintForeground(context);
            }
            finally {
                context.dispose();
            }
        }
    }

    @Override
    protected void paintScreen(Canvas canvas) {
        this.hud.paint(canvas);
        double marks = SEPARATOR_ALPHA * this.fold.presence() * this.fold.strength();
        if (marks > 0.0) {
            canvas.diamond((FOLD_X + MIDDLE_X) / 2.0, RAIL_Y, SEPARATOR_RADIUS, Palette.alpha(Palette.GOLD, marks));
            canvas.diamond((MIDDLE_X + WAGER_X) / 2.0, RAIL_Y, SEPARATOR_RADIUS, Palette.alpha(Palette.GOLD, marks));
        }
        this.amount.paint(canvas);
    }

    @Override
    protected void wheelTurned(double notches) {
        this.amount.turnWheel(notches);
    }

    // -- The state of the table -------------------------------------------------------------------------------------

    /**
     * Takes a state the presenters published. On show, its events are
     * played on the stage; a state that is not the next one in order means
     * one was missed, and the table is put down afresh. Not on show, the
     * state is only kept: the table is put down from it when the screen
     * comes back.
     */
    private void receive(TableState state) {
        if (state.getRevision() > this.table.getRevision()) {
            boolean next = state.getRevision() == this.table.getRevision() + 1;
            this.table = state;
            this.answers++;
            noteBlinds(state);
            if (this.showing) {
                this.hud.thinking(false);
                if (!next) {
                    this.director.restore(state);
                }
                if (!state.getErrorMessage().isEmpty()) {
                    refused(state);
                }
                else if (next) {
                    this.refusals = 0;
                    this.director.play(state, this::settled);
                }
                else {
                    this.refusals = 0;
                    this.stage.then(this::settled);
                }
                refresh();
            }
            repaint();
        }
    }

    /**
     * A request was refused. The human is told why if it was their own
     * action that was refused and it is still their turn, so that they can
     * do something about it, or if the refusal follows an answer to the same
     * request, as when a finished hand could not be saved. Any other refusal
     * only says that the hand had moved on by the time the request arrived;
     * it is not shown, because the table already shows where the hand is.
     */
    private void refused(TableState state) {
        this.refusals++;
        boolean ownAction = this.asked == Request.ACTION || this.asked == Request.NONE;
        boolean afterAnAnswer = this.asked != Request.NONE && this.answers > 1;
        if (afterAnAnswer || ownAction && state.isHumanToAct()) {
            String why = state.getErrorMessage();
            this.stage.then(() -> this.hud.error(why));
        }
        this.stage.then(this::settled);
    }

    /** Remembers the blinds of the hand that has just been dealt, for the top line and for the step of the rail. */
    private void noteBlinds(TableState state) {
        int small = 0;
        int big = 0;
        for (TableEventView event : state.getEvents()) {
            if (TableEventView.BLIND.equals(event.getType())) {
                if (big == 0) {
                    small = event.getAmount();
                }
                big = Math.max(big, event.getAmount());
                small = Math.min(small, event.getAmount());
            }
        }
        if (big > 0) {
            this.bigBlind = big;
            this.hud.blinds(small, big);
        }
    }

    /**
     * The stage has played everything a state caused, or the table has been
     * put down afresh. The controls are brought up to date; a hand is dealt
     * if the screen came on show without one and none has arrived since; and
     * if it is the opponent's turn, the opponent starts to think.
     */
    private void settled() {
        refresh();
        TableState state = this.table;
        if (state.isHandInProgress()) {
            // The hand the screen was waiting to ask for has arrived by itself, as when the screen left and came
            // back while its deal was on its way: nothing is left to ask for, and the turns go on as in any hand.
            this.wantsHand = false;
        }
        boolean free = this.showing && this.inFlight == 0 && this.stage.isIdle();
        if (free && this.wantsHand) {
            this.wantsHand = false;
            send(Request.DEAL, () -> this.startHandController.execute(state.isMatchOver()));
        }
        else if (free && state.isHandInProgress() && state.isOpponentToAct()
                && this.askedAt != state.getRevision() && this.refusals < MOST_REFUSALS) {
            long revision = state.getRevision();
            this.askedAt = revision;
            this.hud.thinking(true);
            this.stage.pause(SHORTEST_BEAT + BEAT_SPREAD * (revision * GOLDEN % 1.0));
            this.stage.then(() -> askOpponent(revision));
            refresh();
        }
        else if (this.showing && this.asked == Request.OPPONENT) {
            // The screen came back while the opponent, asked before it left, is still deciding.
            this.hud.thinking(true);
        }
        repaint();
    }

    /** The beat is over: the opponent's use case is called, unless the table has changed or left meanwhile. */
    private void askOpponent(long revision) {
        if (this.showing && this.inFlight == 0 && this.table.getRevision() == revision) {
            send(Request.OPPONENT, this.opponentActionController::execute);
        }
        else {
            this.hud.thinking(false);
            this.askedAt = NEVER;
        }
    }

    // -- Requests ---------------------------------------------------------------------------------------------------

    /**
     * Sends a call to a controller through the queue and counts it as on its
     * way until the queue has run it and its answers have been applied.
     */
    private void send(Request request, Runnable call) {
        this.inFlight++;
        this.asked = request;
        this.answers = 0;
        refresh();
        this.useCases.submit(() -> {
            try {
                call.run();
            }
            catch (RuntimeException failure) {
                runOnEventThread(() -> this.hud.error(NO_ANSWER));
            }
            finally {
                runOnEventThread(this::answered);
            }
        });
    }

    /**
     * A call has run and its answers have been applied. If the stage is
     * still playing them, it settles the screen when it has finished;
     * otherwise, as when the call published nothing, the screen settles
     * here.
     */
    private void answered() {
        this.inFlight--;
        this.asked = Request.NONE;
        if (this.answers == 0) {
            this.hud.thinking(false);
            this.refusals++;
        }
        settled();
    }

    private void checkOrCall() {
        if (this.table.canCheck()) {
            send(Request.ACTION, this.playerActionController::check);
        }
        else {
            send(Request.ACTION, this.playerActionController::call);
        }
    }

    private void openAmount() {
        this.amount.open(this.table, this.bigBlind);
        this.hud.amountControl(true);
        refresh();
    }

    private void closeAmount() {
        this.amount.close();
        this.hud.amountControl(false);
        refresh();
    }

    private void confirmAmount() {
        if (this.amount.isOpen()) {
            int total = this.amount.getAmount();
            boolean betting = this.amount.isBetting();
            this.amount.close();
            this.hud.amountControl(false);
            if (betting) {
                send(Request.ACTION, () -> this.playerActionController.bet(total));
            }
            else {
                send(Request.ACTION, () -> this.playerActionController.raise(total));
            }
        }
    }

    // -- Controls ---------------------------------------------------------------------------------------------------

    /**
     * Brings the controls on the near rail up to date. They answer only
     * when the stage has played everything, no request is on its way, and
     * the screen is on show; then the three action plaques say what the
     * human may do, or, when the hand is over, one plaque offers the next.
     * At every other moment the action plaques stay where they are, as they
     * were, at a third of their strength.
     */
    private void refresh() {
        TableState state = this.table;
        boolean free = this.showing && this.inFlight == 0 && this.stage.isIdle();
        boolean myTurn = free && state.isHandInProgress() && state.isHumanToAct();
        boolean over = free && state.isHandOver();
        if (!myTurn && this.amount.isOpen()) {
            this.amount.close();
            this.hud.amountControl(false);
        }
        if (myTurn) {
            if (state.canCheck()) {
                this.checkOrCall.setLabel(CHECK);
            }
            else {
                this.checkOrCall.setLabel(CALL + state.getCallAmount());
            }
            this.raising = state.canRaise() || !state.canBet() && state.getCallAmount() > 0;
        }
        boolean actions = !over && !this.amount.isOpen();
        this.fold.setVisible(actions);
        this.checkOrCall.setVisible(actions);
        this.bet.setVisible(actions && !this.raising);
        this.raise.setVisible(actions && this.raising);
        this.nextHand.setVisible(over && !state.isMatchOver());
        this.newMatch.setVisible(over && state.isMatchOver());
        this.fold.setEnabled(myTurn && state.canFold());
        this.checkOrCall.setEnabled(myTurn && (state.canCheck() || state.canCall()));
        this.bet.setEnabled(myTurn && state.canBet());
        this.raise.setEnabled(myTurn && state.canRaise());
        this.nextHand.setEnabled(over);
        this.newMatch.setEnabled(over);
    }

    private Plaque wagerPlaque() {
        Plaque plaque = this.bet;
        if (this.raising) {
            plaque = this.raise;
        }
        return plaque;
    }

    private void bindKeys() {
        bindKey(KeyEvent.VK_ESCAPE, 0, this::escape);
        bindKey(KeyEvent.VK_F, 0, this.fold::activate);
        bindKey(KeyEvent.VK_C, 0, this.checkOrCall::activate);
        bindKey(KeyEvent.VK_B, 0, () -> wagerPlaque().activate());
        bindKey(KeyEvent.VK_R, 0, () -> wagerPlaque().activate());
        bindKey(KeyEvent.VK_O, 0, () -> {
            this.hud.toggleOdds();
            repaint();
        });
        bindKey(KeyEvent.VK_ENTER, 0, this::enter);
        bindKey(KeyEvent.VK_SPACE, 0, this::next);
        bindKey(KeyEvent.VK_RIGHT, 0, () -> nudge(1));
        bindKey(KeyEvent.VK_UP, 0, () -> nudge(1));
        bindKey(KeyEvent.VK_LEFT, 0, () -> nudge(-1));
        bindKey(KeyEvent.VK_DOWN, 0, () -> nudge(-1));
        bindKey(KeyEvent.VK_RIGHT, InputEvent.SHIFT_DOWN_MASK, () -> nudge(BIG_STEP));
        bindKey(KeyEvent.VK_UP, InputEvent.SHIFT_DOWN_MASK, () -> nudge(BIG_STEP));
        bindKey(KeyEvent.VK_LEFT, InputEvent.SHIFT_DOWN_MASK, () -> nudge(-BIG_STEP));
        bindKey(KeyEvent.VK_DOWN, InputEvent.SHIFT_DOWN_MASK, () -> nudge(-BIG_STEP));
        bindKey(KeyEvent.VK_PAGE_UP, 0, () -> nudge(BIG_STEP));
        bindKey(KeyEvent.VK_PAGE_DOWN, 0, () -> nudge(-BIG_STEP));
        bindKey(KeyEvent.VK_HOME, 0, () -> pick(AmountControl.MIN));
        bindKey(KeyEvent.VK_END, 0, () -> pick(AmountControl.ALL_IN));
        bindKey(KeyEvent.VK_M, 0, () -> pick(AmountControl.MIN));
        bindKey(KeyEvent.VK_H, 0, () -> pick(AmountControl.HALF_POT));
        bindKey(KeyEvent.VK_P, 0, () -> pick(AmountControl.POT));
        bindKey(KeyEvent.VK_A, 0, () -> pick(AmountControl.ALL_IN));
    }

    /** Esc goes back one step: out of the amount control if it is open, and otherwise to the menu. */
    private void escape() {
        if (this.amount.isOpen()) {
            closeAmount();
        }
        else {
            leave();
        }
    }

    private void leave() {
        switchTo(this.viewManagerModel, MainMenuView.VIEW_NAME);
    }

    /** Enter confirms the amount if its control is open, and otherwise asks for the next hand or match. */
    private void enter() {
        if (this.amount.isOpen()) {
            confirmAmount();
        }
        else {
            next();
        }
    }

    private void next() {
        this.nextHand.activate();
        this.newMatch.activate();
    }

    private void nudge(int stops) {
        this.amount.nudge(stops);
        repaint();
    }

    private void pick(int which) {
        this.amount.pick(which);
        repaint();
    }

    /** One tick of this screen's timer, in a window: the stage's clock moves on by the time that has passed. */
    private void tick() {
        long now = System.nanoTime();
        double passed = Math.min(LONGEST_TICK, (now - this.lastTick) / NANOS_PER_SECOND);
        this.lastTick = now;
        this.stage.advanceTo(this.stage.clock() + passed);
    }
}
