package view;

import java.awt.Color;
import java.awt.LinearGradientPaint;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import interface_adapter.table.TableState;
import view.stage.Stage;
import view.stage.Stage.Slot;
import view.stage.Stage.Spot;
import view.stage.StagePack;
import view.ui.Canvas;
import view.ui.Palette;
import view.ui.Type;
import view.ui.Viewport;

/**
 * What is written over the table: the line at the top, a label and a figure
 * beside each stack and the pot, a bare figure beside each bet, the name of
 * the human's hand with its chance of winning, the caption that says what
 * just happened, the mark that the opponent is thinking, the rules under the
 * winning cards, and how the hand came out.
 *
 * <p>Nothing here changes by itself. The {@link TableDirector} tells the HUD
 * what to show at the moments the stage reaches on its timeline, so a figure
 * starts to count when its chips arrive and not before; the HUD only eases
 * each change, on the clock of the stage. Places are taken from the stage:
 * a figure stands clear of every stack its spot can hold and of the way the
 * chips slide, and nothing is written where an apparition can stand, which
 * is over a face-up card.
 */
final class TableHud {
    /** Frame pixels round a column of chips that its near shadow darkens. */
    private static final double NEAR_SHADOW = 12;
    private static final int BOX = 4;
    private static final double COUNT_SECONDS = 0.3;
    private static final double FADE_SECONDS = 0.22;
    private static final double CAPTION_SECONDS = 0.26;
    private static final double RESULT_SECONDS = 0.4;

    private static final double MARGIN = 56.0;
    private static final double TOP_BASELINE = 58.0;
    private static final double HAND_NUMBER_ALPHA = 0.85;
    private static final double BLINDS_ALPHA = 0.55;
    private static final double TOP_GAP = 26.0;
    private static final double TOP_DIAMOND = 2.6;
    private static final double TOP_DIAMOND_RISE = 6.0;
    private static final double TOP_DIAMOND_ALPHA = 0.6;

    private static final int LIKELY_COLUMN = 5;
    private static final double LABEL_GAP = 16.0;
    private static final double FIGURE_DROP = 20.0;
    private static final double FAR_SIDE_DROP = 6.0;
    private static final double LABEL_PITCH = 36.0;
    private static final double ABOVE_GAP = 14.0;
    private static final double ABOVE_INSET = 14.0;
    private static final double LABEL_ALPHA = 0.92;
    private static final double FIGURE_ALPHA = 0.95;
    private static final double BET_GAP = 14.0;
    private static final double BET_DROP = 9.0;
    private static final double BET_ALPHA = 0.9;

    private static final double PANEL_LEFT_GAP = 30.0;
    private static final double PANEL_RIGHT_GAP = 28.0;
    private static final double PANEL_DROP = 8.0;
    private static final double PANEL_LABEL_ALPHA = 0.9;
    private static final double PANEL_BAR_DROP = 14.0;
    private static final double PANEL_BAR_HEIGHT = 3.0;
    private static final double PANEL_BAR_ALPHA = 0.95;
    private static final double PANEL_BAR_REST_ALPHA = 0.22;
    private static final double PANEL_WORDS_GAP = 10.0;
    private static final double PANEL_WORDS_ALPHA = 0.6;
    private static final double PANEL_TIE_DROP = 38.0;
    private static final double PANEL_TIE_ALPHA = 0.45;
    private static final double TIE_WORTH_SHOWING = 0.01;

    private static final double CENTRE_X = 960.0;
    private static final double CAPTION_BASELINE = 962.0;
    private static final double CAPTION_ALPHA = 0.92;
    private static final double RESULT_BASELINE = 936.0;
    private static final double RESULT_ALPHA = 0.97;
    private static final double REASON_BASELINE = 968.0;
    private static final double REASON_ALPHA = 0.9;

    private static final double THINKING_RISE = 45.0;
    private static final double THINKING_PITCH = 18.0;
    private static final double THINKING_RADIUS = 3.4;
    private static final double THINKING_REST = 0.22;
    private static final double THINKING_SWING = 0.5;
    private static final double THINKING_PERIOD = 1.8;
    private static final double THINKING_LAG = 0.28;
    private static final int THINKING_MARKS = 3;

    private static final double WINNER_DROP = 5.0;
    private static final double WINNER_REACH = 8.0;
    private static final double WINNER_ALPHA = 0.95;
    private static final double WINNER_WIDTH = 2.0;
    private static final double WINNER_SECONDS = 0.5;

    private static final float CEILING_END = 120f;
    private static final double CEILING_SHADOW = 0.59;
    private static final float RAIL_START = 900f;
    private static final float[] RAIL_STOPS = {0f, 0.55f, 1f};
    private static final double RAIL_MIDDLE = 0.47;
    private static final double RAIL_DEEP = 0.8;
    private static final float DEEP_START = 820f;
    private static final float[] DEEP_STOPS = {0f, 0.5f, 1f};
    private static final double DEEP_MIDDLE = 0.42;
    private static final double DEEP_END = 0.6;
    private static final double POOL_Y = 1000.0;
    private static final double POOL_RADIUS = 620.0;
    private static final double POOL_FLATNESS = 0.42;
    private static final double POOL_ALPHA = 0.43;

    private final Stage stage;
    private final StagePack pack;
    private final Figure[] figures = new Figure[Spot.values().length];
    private final int[] columns;
    private int measuredColumn;

    private String handNumber = "";
    private String blinds = "";

    private String caption = "";
    private String captionBefore = "";
    private boolean captionIsError;
    private boolean captionBeforeWasError;
    private final Glide captionChange = new Glide(1.0);
    private final Glide captionRoom = new Glide(1.0);

    private String handName = "";
    private boolean handOver;
    private double tie;
    private boolean handShown;
    private boolean oddsOn = true;
    private final Glide win = new Glide(0.0);
    private final Glide handAlpha = new Glide(0.0);
    private final Glide barAlpha = new Glide(0.0);

    private boolean thinking;
    private double thinkingSince;
    private final Glide thinkingAlpha = new Glide(0.0);

    private Set<Slot> winners = EnumSet.noneOf(Slot.class);
    private final Glide winnersAlpha = new Glide(0.0);

    private String result = "";
    private String reason = "";
    private String resultNote = "";
    private final Glide resultAlpha = new Glide(0.0);

    private final Glide depth = new Glide(0.0);

    private double panelLeft;
    private double panelRight;
    private double panelBaseline;
    private double thinkingX;
    private double thinkingY;

    /**
     * Creates the HUD of a stage, with nothing on show.
     *
     * @param stage the stage it is painted over
     */
    TableHud(Stage stage) {
        this.stage = stage;
        this.pack = stage.pack();
        this.columns = new int[this.pack.columnCount()];
        this.figures[Spot.PLAYER_STACK.ordinal()] = new Figure(TableWording.YOU);
        this.figures[Spot.OPPONENT_STACK.ordinal()] = new Figure("");
        this.figures[Spot.POT.ordinal()] = new Figure(TableWording.POT);
        this.figures[Spot.PLAYER_BET.ordinal()] = new Figure(null);
        this.figures[Spot.OPPONENT_BET.ordinal()] = new Figure(null);
        measure(LIKELY_COLUMN);
    }

    // -- What the director and the screen tell the HUD ---------------------------------------------------------

    /**
     * Shows a state at once, with nothing easing: the figures, the hand,
     * the marks under the winning cards, and the state's sentence as the
     * caption, marked if it is about a move the language model chose. The
     * screen calls this when it puts the table back as it is.
     *
     * @param state the state to show
     */
    void restore(TableState state) {
        TablePicture picture = TablePicture.of(state, this.pack);
        this.handNumber = TableWording.hand(state.getHandNumber());
        for (Spot spot : Spot.values()) {
            Figure figure = this.figures[spot.ordinal()];
            int amount = picture.chips(spot);
            figure.value.jump(amount);
            figure.alpha.jump(visibility(spot, amount, state.getHandNumber() > 0));
            if (figure.label == null && amount > 0) {
                Rectangle2D chips = boundsOf(spot, amount);
                figure.x.jump(besideBet(figure, chips));
                figure.y.jump(levelWithBet(figure, chips));
            }
        }
        opponentName(state.getOpponentName());
        this.caption = state.getMessage();
        if (state.isHandInProgress()) {
            // While a hand is being played the sentence is about the last move, and is marked as when it was made.
            this.caption = TableWording.attributed(state.getMessage(), state);
        }
        this.captionBefore = "";
        this.captionIsError = false;
        this.captionChange.jump(1.0);
        this.captionRoom.jump(1.0);
        this.thinking = false;
        this.thinkingAlpha.jump(0.0);
        this.result = "";
        this.reason = "";
        this.resultNote = "";
        this.resultAlpha.jump(0.0);
        this.depth.jump(0.0);
        this.winners = EnumSet.noneOf(Slot.class);
        this.winnersAlpha.jump(0.0);
        showHand(state, picture.hasCards(), 0.0);
    }

    /**
     * Brings what is on show into line with a state when the stage has
     * played everything the state caused: each figure counts to its amount
     * if it is not there already, and the hand and its chance are the
     * state's.
     *
     * @param state the state the stage has caught up with
     */
    void settle(TableState state) {
        TablePicture picture = TablePicture.of(state, this.pack);
        this.handNumber = TableWording.hand(state.getHandNumber());
        opponentName(state.getOpponentName());
        for (Spot spot : Spot.values()) {
            chips(spot, picture.chips(spot));
        }
        showHand(state, picture.hasCards(), FADE_SECONDS);
    }

    /**
     * Sets the label beside the opponent's stack.
     *
     * @param name the opponent's name
     */
    void opponentName(String name) {
        this.figures[Spot.OPPONENT_STACK.ordinal()].label = TableWording.capitals(name);
    }

    /**
     * Makes the figure of a spot count to a new amount, from now. A stack is
     * shown from the first time it holds chips; the pot and a bet are shown
     * while they hold chips.
     *
     * @param spot the spot
     * @param amount the amount the figure counts to
     */
    void chips(Spot spot, int amount) {
        double now = now();
        Figure figure = this.figures[spot.ordinal()];
        boolean hidden = figure.alpha.target() == 0.0;
        figure.value.moveTo(amount, now, COUNT_SECONDS);
        double visible = visibility(spot, amount, !hidden || amount > 0);
        figure.alpha.moveTo(visible, now, FADE_SECONDS);
        if (figure.label == null && amount > 0) {
            Rectangle2D chips = boundsOf(spot, amount);
            if (hidden) {
                figure.x.jump(besideBet(figure, chips));
                figure.y.jump(levelWithBet(figure, chips));
            }
            else {
                figure.x.moveTo(besideBet(figure, chips), now, COUNT_SECONDS);
                figure.y.moveTo(levelWithBet(figure, chips), now, COUNT_SECONDS);
            }
        }
        else if (amount > 0) {
            growIfTaller(amount);
        }
    }

    /**
     * Says what just happened.
     *
     * @param text the sentence; an empty one leaves the caption as it is
     */
    void caption(String text) {
        if (!text.isEmpty()) {
            change(text, false);
        }
    }

    /**
     * Says why a request was refused, in the place of the caption and
     * tinted, until the next thing happens.
     *
     * @param text the sentence
     */
    void error(String text) {
        if (showsResult()) {
            this.resultNote = text;
        }
        else {
            change(text, true);
        }
    }

    /**
     * Clears the table of what belonged to the last hand: how it came out
     * and the rules under the winning cards.
     */
    void clearHand() {
        double now = now();
        this.resultAlpha.moveTo(0.0, now, FADE_SECONDS);
        this.winnersAlpha.moveTo(0.0, now, FADE_SECONDS);
        this.captionRoom.moveTo(1.0, now, FADE_SECONDS);
    }

    /**
     * Lets the human's hand and its chance fade: the cards have left the
     * table.
     */
    void hideHand() {
        this.handShown = false;
        this.handAlpha.moveTo(0.0, now(), FADE_SECONDS);
    }

    /**
     * The hand is decided: nothing the human does can change how it comes
     * out, so the chance of winning fades. If community cards are still to
     * be turned, the name of the hand fades with it, because it may not be
     * the name the hand ends with; it comes back when the stage has shown
     * the rest.
     *
     * @param boardToCome whether community cards are still to be turned
     */
    void handDecided(boolean boardToCome) {
        double now = now();
        this.barAlpha.moveTo(0.0, now, FADE_SECONDS);
        if (boardToCome) {
            this.handAlpha.moveTo(0.0, now, FADE_SECONDS);
        }
    }

    /**
     * Sets the number of the hand in the top line.
     *
     * @param number the number of the hand, from 1
     */
    void handNumber(int number) {
        this.handNumber = TableWording.hand(number);
    }

    /**
     * Sets the blinds in the top line.
     *
     * @param small the small blind
     * @param big the big blind
     */
    void blinds(int small, int big) {
        this.blinds = TableWording.blinds(small, big);
    }

    /**
     * Draws a gold rule under each of the winning cards.
     *
     * @param slots the slots of the cards that make the winning hand
     */
    void winners(Set<Slot> slots) {
        this.winners = EnumSet.noneOf(Slot.class);
        this.winners.addAll(slots);
        this.winnersAlpha.jump(0.0);
        this.winnersAlpha.moveTo(1.0, now(), WINNER_SECONDS);
    }

    /**
     * Shows how the hand, or the match, came out, in the place of the
     * caption.
     *
     * @param headline who won, in a few words
     * @param beneath what decided it, in capitals
     */
    void result(String headline, String beneath) {
        double now = now();
        this.result = headline;
        this.reason = beneath;
        this.resultNote = "";
        this.resultAlpha.moveTo(1.0, now, RESULT_SECONDS);
        this.captionRoom.moveTo(0.0, now, FADE_SECONDS);
    }

    /**
     * Shows or hides the mark that the opponent is thinking.
     *
     * @param on true while the opponent is deciding
     */
    void thinking(boolean on) {
        double now = now();
        if (on && !this.thinking) {
            this.thinkingSince = now;
        }
        this.thinking = on;
        double target = 0.0;
        if (on) {
            target = 1.0;
        }
        this.thinkingAlpha.moveTo(target, now, FADE_SECONDS);
    }

    /**
     * Makes room for the control that sets an amount, or gives the room
     * back: the near rail sinks deeper into shadow and the caption steps
     * aside.
     *
     * @param open true while the control is open
     */
    void amountControl(boolean open) {
        double now = now();
        double target = 0.0;
        if (open) {
            target = 1.0;
        }
        this.depth.moveTo(target, now, FADE_SECONDS);
        if (this.resultAlpha.target() == 0.0) {
            this.captionRoom.moveTo(1.0 - target, now, FADE_SECONDS);
        }
    }

    /**
     * Shows the human's hand and its chance if they are hidden, and hides
     * them if they are shown.
     */
    void toggleOdds() {
        this.oddsOn = !this.oddsOn;
        double target = 0.0;
        if (this.oddsOn && this.handShown) {
            target = 1.0;
        }
        this.handAlpha.moveTo(target, now(), FADE_SECONDS);
    }

    // -- What a test or a tool can ask ------------------------------------------------------------------------

    /**
     * Returns the amount the figure of a spot shows or is counting to.
     *
     * @param spot the spot
     * @return the amount
     */
    int amountAt(Spot spot) {
        return (int) Math.round(this.figures[spot.ordinal()].value.target());
    }

    /**
     * Returns the amount the figure of a spot shows at this moment, which
     * differs from {@link #amountAt} while the figure is counting.
     *
     * @param spot the spot
     * @return the amount as it is painted now
     */
    int amountPaintedAt(Spot spot) {
        return (int) Math.round(this.figures[spot.ordinal()].value.at(now()));
    }

    /**
     * Returns whether the figure of a spot is on show or fading in.
     *
     * @param spot the spot
     * @return true if it is shown
     */
    boolean showsFigure(Spot spot) {
        return this.figures[spot.ordinal()].alpha.target() > 0.0;
    }

    String getCaption() {
        return this.caption;
    }

    boolean isCaptionAnError() {
        return this.captionIsError;
    }

    /**
     * Returns what went wrong after the hand ended, as it is written under
     * the result, or an empty text.
     */
    String getResultNote() {
        String note = "";
        if (showsResult()) {
            note = this.resultNote;
        }
        return note;
    }

    String getResult() {
        return this.result;
    }

    String getReason() {
        return this.reason;
    }

    /**
     * Returns whether how the hand came out is on show.
     */
    boolean showsResult() {
        return this.resultAlpha.target() > 0.0;
    }

    boolean isThinking() {
        return this.thinking;
    }

    /**
     * Returns the slots that have a rule under them, as a set that cannot be
     * changed; empty when no winning cards are marked.
     */
    Set<Slot> getWinners() {
        Set<Slot> marked = EnumSet.noneOf(Slot.class);
        if (this.winnersAlpha.target() > 0.0) {
            marked.addAll(this.winners);
        }
        return Set.copyOf(marked);
    }

    String getHandName() {
        return this.handName;
    }

    /**
     * Returns whether the human's hand and its chance are on show.
     */
    boolean showsHand() {
        return this.handAlpha.target() > 0.0;
    }

    /**
     * Returns whether the chance of winning is on show beside the hand.
     */
    boolean showsChance() {
        return showsHand() && this.barAlpha.target() > 0.0;
    }

    /**
     * Returns the chance of winning the panel shows or is counting to, as a
     * whole number of percent.
     */
    int getWinPercent() {
        return TableWording.percentNumber(this.win.target());
    }

    String getTopLine() {
        return TableWording.join(this.handNumber, this.blinds);
    }

    // -- Painting ---------------------------------------------------------------------------------------------

    /**
     * Paints the HUD over the picture of the stage.
     *
     * @param canvas a painter in design units, which are the pixels of the
     *        stage
     */
    void paint(Canvas canvas) {
        double now = now();
        Rectangle2D frame = new Rectangle2D.Double(0.0, 0.0, Viewport.DESIGN_WIDTH, Viewport.DESIGN_HEIGHT);
        canvas.withClip(frame, () -> {
            paintShadows(canvas, frame, now);
            paintTopLine(canvas);
            for (Spot spot : Spot.values()) {
                paintFigure(canvas, spot, now);
            }
            paintHand(canvas, now);
            paintWinners(canvas, now);
            paintThinking(canvas, now);
            paintCaption(canvas, now);
            paintResult(canvas, now);
        });
    }

    /** The top of the picture and the near rail sink into shadow, so that what is written there can be read. */
    private void paintShadows(Canvas canvas, Rectangle2D frame, double now) {
        canvas.fill(new Rectangle2D.Double(0.0, 0.0, frame.getWidth(), CEILING_END),
                new LinearGradientPaint(0f, 0f, 0f, CEILING_END, new float[] {0f, 1f}, new Color[] {
                    Palette.alpha(Color.BLACK, CEILING_SHADOW), Palette.alpha(Color.BLACK, 0.0)}));
        canvas.fill(new Rectangle2D.Double(0.0, RAIL_START, frame.getWidth(), frame.getHeight() - RAIL_START),
                new LinearGradientPaint(0f, RAIL_START, 0f, (float) frame.getHeight(), RAIL_STOPS, new Color[] {
                    Palette.alpha(Color.BLACK, 0.0), Palette.alpha(Color.BLACK, RAIL_MIDDLE),
                    Palette.alpha(Color.BLACK, RAIL_DEEP)}));
        double deep = this.depth.at(now);
        if (deep > 0.0) {
            Rectangle2D floor = new Rectangle2D.Double(0.0, DEEP_START, frame.getWidth(),
                    frame.getHeight() - DEEP_START);
            canvas.fill(floor, new LinearGradientPaint(0f, DEEP_START, 0f, (float) frame.getHeight(), DEEP_STOPS,
                    new Color[] {Palette.alpha(Color.BLACK, 0.0), Palette.alpha(Color.BLACK, DEEP_MIDDLE * deep),
                        Palette.alpha(Color.BLACK, DEEP_END * deep)}));
            canvas.pool(CENTRE_X, POOL_Y, POOL_RADIUS, POOL_RADIUS * POOL_FLATNESS, Color.BLACK, POOL_ALPHA * deep,
                    frame);
        }
    }

    /** Which hand this is and what the blinds are, at the top right; the way back is a control of the screen. */
    private void paintTopLine(Canvas canvas) {
        double right = Viewport.DESIGN_WIDTH - MARGIN;
        if (!this.blinds.isEmpty()) {
            right -= canvas.haloText(this.blinds, Type.TOP_LINE_LINING, Palette.alpha(Palette.IVORY, BLINDS_ALPHA),
                    right, TOP_BASELINE, Canvas.RIGHT);
        }
        if (!this.blinds.isEmpty() && !this.handNumber.isEmpty()) {
            right -= TOP_GAP;
            canvas.diamond(right, TOP_BASELINE - TOP_DIAMOND_RISE, TOP_DIAMOND,
                    Palette.alpha(Palette.GOLD, TOP_DIAMOND_ALPHA));
            right -= TOP_GAP;
        }
        canvas.haloText(this.handNumber, Type.TOP_LINE_LINING, Palette.alpha(Palette.GOLD, HAND_NUMBER_ALPHA),
                right, TOP_BASELINE, Canvas.RIGHT);
    }

    /** A stack and the pot have a label over their figure; a bet has a bare figure. */
    private void paintFigure(Canvas canvas, Spot spot, double now) {
        Figure figure = this.figures[spot.ordinal()];
        double alpha = figure.alpha.at(now);
        if (alpha > 0.0) {
            String amount = String.valueOf(Math.round(figure.value.at(now)));
            double x = figure.x.at(now);
            if (figure.label == null) {
                canvas.haloText(amount, Type.FIGURE_SMALL, Palette.alpha(Palette.IVORY, BET_ALPHA * alpha), x,
                        figure.y.at(now), figure.anchor);
            }
            else {
                canvas.haloText(figure.label, Type.LABEL, Palette.alpha(Palette.GOLD, LABEL_ALPHA * alpha), x,
                        figure.labelBaseline, Canvas.LEFT);
                canvas.haloText(amount, Type.FIGURE, Palette.alpha(Palette.IVORY, FIGURE_ALPHA * alpha), x,
                        figure.y.at(now), Canvas.LEFT);
            }
        }
    }

    /**
     * Beside the human's cards, on one line: the name of the hand at the
     * near end and the chance of winning at the far end, over a hairline bar
     * that is gold as far as the chance goes.
     */
    private void paintHand(Canvas canvas, double now) {
        double alpha = this.handAlpha.at(now);
        if (alpha > 0.0) {
            canvas.haloText(this.handName, Type.HAND_NAME, Palette.alpha(Palette.IVORY, PANEL_LABEL_ALPHA * alpha),
                    this.panelLeft, this.panelBaseline, Canvas.LEFT);
            double odds = alpha * this.barAlpha.at(now);
            if (odds > 0.0) {
                paintChance(canvas, odds, now);
            }
        }
    }

    private void paintChance(Canvas canvas, double alpha, double now) {
        double chance = Math.max(0.0, Math.min(1.0, this.win.at(now)));
        double width = this.panelRight - this.panelLeft;
        double filled = width * chance;
        double bar = this.panelBaseline + PANEL_BAR_DROP;
        canvas.fill(new Rectangle2D.Double(this.panelLeft, bar, filled, PANEL_BAR_HEIGHT),
                Palette.alpha(Palette.GOLD, PANEL_BAR_ALPHA * alpha));
        canvas.fill(new Rectangle2D.Double(this.panelLeft + filled, bar, width - filled, PANEL_BAR_HEIGHT),
                Palette.alpha(Palette.IVORY, PANEL_BAR_REST_ALPHA * alpha));
        double words = canvas.haloText(TableWording.TO_WIN, Type.HINT, Palette.alpha(Palette.IVORY,
                PANEL_WORDS_ALPHA * alpha), this.panelRight, this.panelBaseline, Canvas.RIGHT);
        canvas.haloText(TableWording.percent(chance), Type.PERCENT, Palette.alpha(Palette.IVORY,
                FIGURE_ALPHA * alpha), this.panelRight - words - PANEL_WORDS_GAP, this.panelBaseline, Canvas.RIGHT);
        if (this.tie >= TIE_WORTH_SHOWING) {
            canvas.haloText(TableWording.tie(this.tie), Type.ASIDE, Palette.alpha(Palette.IVORY,
                    PANEL_TIE_ALPHA * alpha), this.panelRight, this.panelBaseline + PANEL_TIE_DROP, Canvas.RIGHT);
        }
    }

    /** A short gold rule under each card of the winning hand. */
    private void paintWinners(Canvas canvas, double now) {
        double alpha = this.winnersAlpha.at(now);
        if (alpha > 0.0) {
            for (Slot slot : this.winners) {
                Rectangle2D card = this.stage.slotBounds(slot);
                canvas.rule(card.getMinX() - WINNER_REACH, card.getMaxX() + WINNER_REACH,
                        card.getMaxY() + WINNER_DROP, Palette.GOLD, WINNER_ALPHA * alpha, true, WINNER_WIDTH);
            }
        }
    }

    /** Three small diamonds over the opponent's cards, each brightening and dimming a little after the last. */
    private void paintThinking(Canvas canvas, double now) {
        double alpha = this.thinkingAlpha.at(now);
        if (alpha > 0.0) {
            double turn = (now - this.thinkingSince) / THINKING_PERIOD;
            for (int mark = 0; mark < THINKING_MARKS; mark++) {
                double wave = (1.0 - Math.cos(2.0 * Math.PI * (turn - mark * THINKING_LAG))) / 2.0;
                double x = this.thinkingX + (mark - (THINKING_MARKS - 1) / 2.0) * THINKING_PITCH;
                canvas.diamond(x, this.thinkingY, THINKING_RADIUS,
                        Palette.alpha(Palette.IVORY, (THINKING_REST + THINKING_SWING * wave) * alpha));
            }
        }
    }

    /** The sentence about what just happened; the one before it fades out as it fades in. */
    private void paintCaption(Canvas canvas, double now) {
        double room = this.captionRoom.at(now);
        double arrived = this.captionChange.at(now);
        if (room > 0.0) {
            if (arrived < 1.0) {
                canvas.haloText(this.captionBefore, Type.CAPTION, captionInk(this.captionBeforeWasError,
                        (1.0 - arrived) * room), CENTRE_X, CAPTION_BASELINE, Canvas.CENTER);
            }
            canvas.haloText(this.caption, Type.CAPTION, captionInk(this.captionIsError, arrived * room), CENTRE_X,
                    CAPTION_BASELINE, Canvas.CENTER);
        }
    }

    /**
     * How the hand came out, larger, with what decided it beneath in
     * capitals. If something went wrong after the hand ended, that is said
     * beneath instead.
     */
    private void paintResult(Canvas canvas, double now) {
        double alpha = this.resultAlpha.at(now);
        if (alpha > 0.0) {
            canvas.haloText(this.result, Type.RESULT, Palette.alpha(Palette.IVORY, RESULT_ALPHA * alpha), CENTRE_X,
                    RESULT_BASELINE, Canvas.CENTER);
            if (this.resultNote.isEmpty()) {
                canvas.haloText(this.reason, Type.TOP_LINE_LINING,
                        Palette.alpha(Palette.GOLD, REASON_ALPHA * alpha), CENTRE_X, REASON_BASELINE, Canvas.CENTER);
            }
            else {
                canvas.haloText(this.resultNote, Type.REMARK, captionInk(true, alpha), CENTRE_X, REASON_BASELINE,
                        Canvas.CENTER);
            }
        }
    }

    private static Color captionInk(boolean error, double alpha) {
        Color ink = Palette.IVORY;
        if (error) {
            ink = Palette.ROSE;
        }
        return Palette.alpha(ink, CAPTION_ALPHA * alpha);
    }

    // -- Places -----------------------------------------------------------------------------------------------

    /**
     * Works out where everything stands, from the stage. Chips slide between
     * a stack and its owner's bet, so nothing is written between the two:
     * the figure of a bet stands on the side of its chips that is away from
     * the stack, and the label of a stack whose chips set out across the
     * place beside it stands over the stack instead. The other labels stand
     * to the right of the tallest columns their spot is likely to hold. The
     * hand's line starts beside the human's cards, level with their middle,
     * and runs under the human's bet as far as the bet can reach; the
     * thinking mark stands over the opponent's cards.
     */
    private void measure(int tallestColumn) {
        this.measuredColumn = Math.min(tallestColumn, this.pack.maxColumn());
        int[] full = new int[this.columns.length];
        Arrays.fill(full, this.measuredColumn);
        placeLabel(Spot.PLAYER_STACK, Spot.PLAYER_BET, full);
        placeLabel(Spot.OPPONENT_STACK, Spot.OPPONENT_BET, full);
        placeLabel(Spot.POT, Spot.POT, full);
        placeBet(Spot.PLAYER_BET, Spot.PLAYER_STACK, Slot.PLAYER_1, Slot.PLAYER_2);
        placeBet(Spot.OPPONENT_BET, Spot.OPPONENT_STACK, Slot.OPPONENT_1, Slot.OPPONENT_2);
        Rectangle2D nearCard = this.stage.slotBounds(Slot.PLAYER_2);
        this.panelLeft = nearCard.getMaxX() + PANEL_LEFT_GAP;
        this.panelRight = boundsOf(Spot.PLAYER_BET, full).getMaxX() + PANEL_RIGHT_GAP;
        this.panelBaseline = nearCard.getCenterY() + PANEL_DROP;
        Rectangle2D farLeft = this.stage.slotBounds(Slot.OPPONENT_1);
        Rectangle2D farRight = this.stage.slotBounds(Slot.OPPONENT_2);
        this.thinkingX = (farLeft.getMinX() + farRight.getMaxX()) / 2.0;
        this.thinkingY = Math.min(farLeft.getMinY(), farRight.getMinY()) - THINKING_RISE;
    }

    /**
     * Places the label and the figure of a stack or of the pot: over the
     * chips if the chips leave towards the right, where the label would
     * otherwise stand, and to the right of the chips if not.
     */
    private void placeLabel(Spot spot, Spot chipsGoTo, int[] full) {
        Figure figure = this.figures[spot.ordinal()];
        Rectangle2D chips = boundsOf(spot, full);
        if (this.stage.spotAnchor(chipsGoTo).getX() > this.stage.spotAnchor(spot).getX()) {
            figure.x.jump(chips.getMinX() + ABOVE_INSET);
            figure.y.jump(chips.getMinY() - ABOVE_GAP);
        }
        else {
            double drop = 0.0;
            if (spot == Spot.OPPONENT_STACK) {
                drop = FAR_SIDE_DROP;
            }
            figure.x.jump(chips.getMaxX() + LABEL_GAP);
            figure.y.jump(chips.getCenterY() + FIGURE_DROP + drop);
        }
        figure.labelBaseline = figure.y.target() - LABEL_PITCH;
    }

    /**
     * Says how the figure of a bet is set: ending to the left of the chips
     * if the stack is to their right, and otherwise starting to their right;
     * and never lower than the near edge of its player's cards. The second
     * rule keeps the opponent's figure out of the apparitions of the
     * community cards, which stand just below the opponent's row and, by the
     * design of the table, never reach into it.
     */
    private void placeBet(Spot bet, Spot stack, Slot firstCard, Slot secondCard) {
        Figure figure = this.figures[bet.ordinal()];
        figure.anchor = Canvas.LEFT;
        if (this.stage.spotAnchor(stack).getX() > this.stage.spotAnchor(bet).getX()) {
            figure.anchor = Canvas.RIGHT;
        }
        figure.lowest = Math.max(this.stage.slotBounds(firstCard).getMaxY(),
                this.stage.slotBounds(secondCard).getMaxY());
    }

    /** Returns the baseline of the figure of a bet: level with the middle of its chips, as far as it may go. */
    private static double levelWithBet(Figure figure, Rectangle2D chips) {
        return Math.min(chips.getCenterY() + BET_DROP, figure.lowest);
    }

    /** Returns where the figure of a bet stands beside its chips, on the side its anchor says. */
    private static double besideBet(Figure figure, Rectangle2D chips) {
        double x = chips.getMaxX() + BET_GAP;
        if (figure.anchor == Canvas.RIGHT) {
            x = chips.getMinX() - BET_GAP;
        }
        return x;
    }

    /** Moves the labels out if a stack has grown taller than any the places were worked out for. */
    private void growIfTaller(int amount) {
        this.pack.breakdown(amount, this.columns);
        int tallest = 0;
        for (int count : this.columns) {
            tallest = Math.max(tallest, count);
        }
        if (tallest > this.measuredColumn) {
            measure(tallest);
        }
    }

    /**
     * Returns the part of the picture that an amount of chips takes at a
     * spot. The figure of a bet stands just to the left of it, and level
     * with it.
     */
    private Rectangle2D boundsOf(Spot spot, int amount) {
        this.pack.breakdown(amount, this.columns);
        return boundsOf(spot, this.columns);
    }

    /**
     * Returns the part of the picture that the given columns of chips take
     * at a spot: the chips themselves and the dark of the shadow close
     * around them. The shadow fades out far beyond that, and a figure may
     * stand in the last of it.
     */
    private Rectangle2D boundsOf(Spot spot, int[] counts) {
        Rectangle2D bounds = null;
        double[] box = new double[BOX];
        for (int column = 0; column < counts.length; column++) {
            if (counts[column] > 0) {
                this.pack.columnBounds(spot.ordinal(), column, counts[column], box);
                Rectangle2D chips = new Rectangle2D.Double(box[0] - NEAR_SHADOW, box[1] - NEAR_SHADOW,
                        box[2] + 2 * NEAR_SHADOW, box[BOX - 1] + 2 * NEAR_SHADOW);
                if (bounds == null) {
                    bounds = chips;
                }
                else {
                    bounds = bounds.createUnion(chips);
                }
            }
        }
        if (bounds == null) {
            bounds = new Rectangle2D.Double(this.stage.spotAnchor(spot).getX(), this.stage.spotAnchor(spot).getY(),
                    0.0, 0.0);
        }
        return bounds;
    }

    // -- Small things -----------------------------------------------------------------------------------------

    private double now() {
        return this.stage.clock();
    }

    private void change(String text, boolean error) {
        if (!text.equals(this.caption) || error != this.captionIsError) {
            double now = now();
            this.captionBefore = this.caption;
            this.captionBeforeWasError = this.captionIsError;
            this.caption = text;
            this.captionIsError = error;
            this.captionChange.jump(0.0);
            this.captionChange.moveTo(1.0, now, CAPTION_SECONDS);
        }
    }

    /**
     * Takes the hand and its chance from a state. They are shown while the
     * human's cards lie on the table and the human has a chance to speak of;
     * once the hand is over only its name is left.
     */
    private void showHand(TableState state, boolean cardsOnTable, double seconds) {
        double now = now();
        boolean known = state.getWinChance() >= 0.0;
        this.handShown = cardsOnTable && known;
        if (this.handShown) {
            this.handName = TableWording.capitals(state.getHumanHandName());
            this.handOver = state.isHandOver();
            this.tie = state.getTieChance();
            if (this.handAlpha.target() == 0.0 || seconds == 0.0) {
                this.win.jump(state.getWinChance());
            }
            else {
                this.win.moveTo(state.getWinChance(), now, COUNT_SECONDS);
            }
        }
        double alpha = 0.0;
        if (this.handShown && this.oddsOn) {
            alpha = 1.0;
        }
        double bar = 1.0;
        if (this.handOver) {
            bar = 0.0;
        }
        if (seconds == 0.0) {
            this.handAlpha.jump(alpha);
            this.barAlpha.jump(bar);
        }
        else {
            this.handAlpha.moveTo(alpha, now, seconds);
            this.barAlpha.moveTo(bar, now, seconds);
        }
    }

    /** A stack is shown once a match is under way; the pot and a bet are shown while they hold chips. */
    private double visibility(Spot spot, int amount, boolean matchUnderWay) {
        boolean stack = spot == Spot.PLAYER_STACK || spot == Spot.OPPONENT_STACK;
        double alpha = 0.0;
        if (amount > 0 || stack && matchUnderWay) {
            alpha = 1.0;
        }
        return alpha;
    }

    /**
     * The figure of one spot: what it shows, how visible it is, and where it
     * stands. A figure with a label starts at its place, its label over it;
     * one without, a bet's, starts or ends there, as its anchor says.
     */
    private static final class Figure {
        private final Glide value = new Glide(0.0);
        private final Glide alpha = new Glide(0.0);
        private final Glide x = new Glide(0.0);
        private final Glide y = new Glide(0.0);
        private String label;
        private double labelBaseline;
        private double anchor = Canvas.RIGHT;
        private double lowest = Double.MAX_VALUE;

        Figure(String label) {
            this.label = label;
        }
    }
}
