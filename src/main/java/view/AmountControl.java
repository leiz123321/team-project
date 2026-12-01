package view;

import java.util.ArrayList;
import java.util.List;

import interface_adapter.table.TableState;
import view.ui.Animator;
import view.ui.Canvas;
import view.ui.Control;
import view.ui.KeyHints;
import view.ui.Palette;
import view.ui.RailSlider;
import view.ui.TextLink;
import view.ui.Type;

/**
 * The control that sets the amount of a bet or a raise, as in the design
 * study: the amount in large figures, a hairline rail with a diamond riding
 * on it, and the quick picks MIN, ½ POT, POT, and ALL IN under it. It takes
 * the place of the three action plaques while it is open. Under the picks
 * is a line with two words on it that can be clicked: BET or RAISE, which
 * confirms the amount, and BACK, which closes the control. Each stands after
 * the name of the key that does the same, Enter and Esc.
 *
 * <p>Every amount is the total the human bets or raises to on this betting
 * round. The rail runs from the smallest legal amount to the largest, which
 * is all the human's chips, and stops at every multiple of the big blind
 * between them; the arrow keys and the mouse wheel move the diamond from
 * stop to stop. A quick pick sets its amount exactly, whether or not it is
 * a stop.
 *
 * <p>"Pot" means a raise of the size of the pot: the human calls, and then
 * adds as much as the pot then holds. "½ pot" adds half of that. With
 * nothing in front of the human on this round that is the call amount plus
 * half of the pot and the call amount. Both are brought into the legal
 * range, and a pick is shown only when its amount differs from the picks
 * before it and from ALL IN.
 */
final class AmountControl {

    /** The quick pick of the smallest legal amount. */
    static final int MIN = 0;

    /** The quick pick of half the pot. */
    static final int HALF_POT = 1;

    /** The quick pick of the pot. */
    static final int POT = 2;

    /** The quick pick of all the human's chips. */
    static final int ALL_IN = 3;

    private static final List<String> PICK_NAMES = List.of("MIN", "½ POT", "POT", "ALL IN");
    private static final String BET = "BET";
    private static final String RAISE = "RAISE";
    private static final String RAISE_TO = "RAISE TO";
    private static final String BACK = "BACK";
    private static final String AMOUNT_WORD = "amount";
    private static final String NO_MEANING = "";
    private static final String ARROW_KEYS = "" + KeyHints.LEFT + ' ' + KeyHints.RIGHT;
    private static final String ENTER_KEY = "ENTER";
    private static final String ESC_KEY = "ESC";

    private static final double CENTRE_X = 960.0;
    private static final double LABEL_BASELINE = 900.0;
    private static final double LABEL_ALPHA = 0.92;
    private static final double FIGURE_BASELINE = 958.0;
    private static final double FIGURE_ALPHA = 0.98;
    private static final double RAIL_LEFT = 560.0;
    private static final double RAIL_RIGHT = 1360.0;
    private static final double RAIL_Y = 990.0;
    private static final double PICK_BASELINE = 1040.0;
    private static final double PICK_PITCH = 160.0;
    private static final double PICK_ALPHA = 0.55;
    private static final double PICK_DIAMOND_RISE = 6.0;
    private static final double PICK_DIAMOND = 2.4;
    private static final double PICK_DIAMOND_ALPHA = 0.6;
    private static final double HINTS_BASELINE = 1068.0;
    /** How far above their baseline the two words answer: less than a link usually does. */
    private static final double WORD_REACH_ABOVE = 12.0;
    private static final double HINTS_ALPHA = 0.9;
    private static final double HINTS_GAP = 44.0;
    private static final double WORD_ALPHA = 0.7;

    private final RailSlider rail;
    private final TextLink confirm;
    private final TextLink back;
    private final List<TextLink> picks = new ArrayList<>();
    private final List<Control> controls = new ArrayList<>();
    private final int[] pickAmounts = new int[PICK_NAMES.size()];
    private final List<Integer> stops = new ArrayList<>();
    private boolean open;
    private boolean betting;
    private int amount;
    private double wheel;
    private double hintsLeft;
    private double confirmKeyLeft;
    private double backKeyLeft;

    /**
     * Creates the control, closed.
     *
     * @param animator the animator of the screen the control is on
     * @param onConfirm what a click on BET or RAISE does: the screen places
     *        the bet or the raise of the amount the control is set to
     * @param onBack what a click on BACK does: the screen closes the control
     */
    AmountControl(Animator animator, Runnable onConfirm, Runnable onBack) {
        this.rail = new RailSlider(animator, RAIL_LEFT, RAIL_RIGHT, RAIL_Y, 0, 1);
        this.rail.onChange(stop -> choose(this.stops.get(Math.min(stop, this.stops.size() - 1)), false));
        this.controls.add(this.rail);
        // The two words lie close under the picks. They answer only from just above their own letters, below
        // the reach of the picks, so that a click beside a pick cannot place a bet by mistake; and they come
        // before the picks, so that the picks are offered the pointer first.
        this.confirm = new TextLink(animator, RAISE, Type.LABEL, CENTRE_X, HINTS_BASELINE, Canvas.LEFT, WORD_ALPHA,
                onConfirm);
        this.back = new TextLink(animator, BACK, Type.LABEL, CENTRE_X, HINTS_BASELINE, Canvas.LEFT, WORD_ALPHA,
                onBack);
        this.confirm.setReachAbove(WORD_REACH_ABOVE);
        this.back.setReachAbove(WORD_REACH_ABOVE);
        this.controls.add(this.confirm);
        this.controls.add(this.back);
        for (int pick = 0; pick < PICK_NAMES.size(); pick++) {
            int which = pick;
            TextLink link = new TextLink(animator, PICK_NAMES.get(pick), Type.LABEL_LINING, CENTRE_X, PICK_BASELINE,
                    Canvas.CENTER, PICK_ALPHA, () -> pick(which));
            this.picks.add(link);
            this.controls.add(link);
        }
        for (Control control : this.controls) {
            control.setVisible(false);
        }
    }

    /**
     * Returns the parts of this control that answer to the pointer, for the
     * screen to put on itself: the rail, the word that confirms, the word
     * that goes back, and the four picks.
     */
    List<Control> controls() {
        return List.copyOf(this.controls);
    }

    /**
     * Opens the control for the bet or the raise the human may make now. The
     * amount starts at the smallest legal one.
     *
     * @param state the state of the table; the human must be allowed to bet
     *        or to raise
     * @param bigBlind the big blind, which is the step of the rail; 0 if it
     *        is not known
     */
    void open(TableState state, int bigBlind) {
        int smallest = state.getMinWager();
        int largest = Math.max(smallest, state.getMaxWager());
        this.betting = state.canBet();
        this.open = true;
        this.wheel = 0.0;
        layStops(smallest, largest, Math.max(1, bigBlind));
        if (this.stops.size() > 1) {
            this.rail.setRange(0, this.stops.size() - 1);
            this.rail.setEnabled(true);
        }
        else {
            // All the human can put in is everything: the rail has one stop, and the diamond stays on it.
            this.rail.setRange(0, 1);
            this.rail.setValue(1);
            this.rail.setEnabled(false);
        }
        this.rail.setEndLabels(String.valueOf(smallest), String.valueOf(largest));
        this.rail.setVisible(true);
        layPicks(state, smallest, largest);
        layWords();
        this.amount = smallest;
        choose(smallest, true);
    }

    /**
     * Closes the control.
     */
    void close() {
        this.open = false;
        for (Control control : this.controls) {
            control.setVisible(false);
        }
    }

    boolean isOpen() {
        return this.open;
    }

    /**
     * Returns the amount the control is set to: the total to bet or to raise
     * to.
     */
    int getAmount() {
        return this.amount;
    }

    /**
     * Returns whether the amount is for a bet; otherwise it is for a raise.
     */
    boolean isBetting() {
        return this.betting;
    }

    /**
     * Moves the amount by a number of stops of the rail, which are one big
     * blind apart, as the arrow keys do. From an amount between two stops
     * the first step goes to the nearer stop in that direction.
     *
     * @param steps how many stops; negative is towards the smallest amount
     */
    void nudge(int steps) {
        if (this.open && steps != 0) {
            int below = 0;
            for (int stop = 0; stop < this.stops.size(); stop++) {
                if (this.stops.get(stop) <= this.amount) {
                    below = stop;
                }
            }
            int from = below;
            if (steps < 0 && this.stops.get(below) < this.amount) {
                from = below + 1;
            }
            int stop = Math.max(0, Math.min(this.stops.size() - 1, from + steps));
            choose(this.stops.get(stop), true);
        }
    }

    /**
     * Takes a turn of the mouse wheel that no part of the control was under:
     * away from the user raises the amount, one stop for each notch.
     *
     * @param notches how far the wheel turned; positive is towards the user
     */
    void turnWheel(double notches) {
        this.wheel -= notches;
        int steps = (int) this.wheel;
        this.wheel -= steps;
        nudge(steps);
    }

    /**
     * Sets the amount to that of a quick pick, if the pick is on show.
     *
     * @param which {@link #MIN}, {@link #HALF_POT}, {@link #POT}, or
     *        {@link #ALL_IN}
     */
    void pick(int which) {
        if (this.open && this.picks.get(which).isVisible()) {
            choose(this.pickAmounts[which], true);
        }
    }

    /**
     * Returns whether a quick pick is on show.
     *
     * @param which the pick
     * @return true if it can be chosen
     */
    boolean offers(int which) {
        return this.open && this.picks.get(which).isVisible();
    }

    /**
     * Returns the amount a quick pick stands for.
     *
     * @param which the pick
     * @return the total to bet or to raise to
     */
    int amountOf(int which) {
        return this.pickAmounts[which];
    }

    /**
     * Returns where a quick pick is, for a tool that clicks on it.
     *
     * @param which the pick
     * @return the point, horizontally and vertically, in design units
     */
    double[] pickPoint(int which) {
        return new double[] {this.picks.get(which).centreX(), this.picks.get(which).centreY()};
    }

    /**
     * Returns the word that confirms the amount when it is clicked.
     *
     * @return "BET" or "RAISE"
     */
    String confirmWord() {
        return this.confirm.getText();
    }

    /**
     * Returns where the word that confirms the amount is, for a tool that
     * clicks on it.
     *
     * @return the point, horizontally and vertically, in design units
     */
    double[] confirmPoint() {
        return new double[] {this.confirm.centreX(), this.confirm.centreY()};
    }

    /**
     * Returns where the word that closes the control is, for a tool that
     * clicks on it.
     *
     * @return the point, horizontally and vertically, in design units
     */
    double[] backPoint() {
        return new double[] {this.back.centreX(), this.back.centreY()};
    }

    /**
     * Returns where on the rail the stop nearest to an amount is, for a tool
     * that clicks on it.
     *
     * @param ofAmount the amount
     * @return the point, horizontally and vertically, in design units
     */
    double[] railPoint(int ofAmount) {
        return new double[] {this.rail.xOf(nearestStop(ofAmount)), this.rail.getY()};
    }

    /**
     * Returns the amount of the stop nearest to an amount.
     *
     * @param ofAmount the amount
     * @return an amount the rail can be set to by the pointer
     */
    int stopNear(int ofAmount) {
        return this.stops.get(nearestStop(ofAmount));
    }

    /**
     * Paints the parts of the control that do not answer to the pointer: the
     * label, the amount, the marks between the picks, and the key hints,
     * which are what the arrow keys do and the name of the key before each
     * of the two words. The rail, the picks, and the two words are painted
     * by the screen.
     *
     * @param canvas the painter of the screen
     */
    void paint(Canvas canvas) {
        double presence = this.rail.presence();
        if (presence > 0.0) {
            canvas.withAlpha(presence, () -> {
                String label = RAISE_TO;
                if (this.betting) {
                    label = BET;
                }
                canvas.haloText(label, Type.AMOUNT_LABEL, Palette.alpha(Palette.GOLD, LABEL_ALPHA), CENTRE_X,
                        LABEL_BASELINE, Canvas.CENTER);
                canvas.haloText(String.valueOf(this.amount), Type.FIGURE_LARGE,
                        Palette.alpha(Palette.IVORY, FIGURE_ALPHA), CENTRE_X, FIGURE_BASELINE, Canvas.CENTER);
                paintPickMarks(canvas);
                KeyHints.paint(canvas, this.hintsLeft, HINTS_BASELINE, HINTS_ALPHA, ARROW_KEYS, AMOUNT_WORD);
                KeyHints.paint(canvas, this.confirmKeyLeft, HINTS_BASELINE, HINTS_ALPHA, ENTER_KEY, NO_MEANING);
                KeyHints.paint(canvas, this.backKeyLeft, HINTS_BASELINE, HINTS_ALPHA, ESC_KEY, NO_MEANING);
            });
        }
    }

    /** A small diamond halfway between each two picks that are on show. */
    private void paintPickMarks(Canvas canvas) {
        TextLink before = null;
        for (TextLink pick : this.picks) {
            if (pick.isVisible() && before != null) {
                canvas.diamond((before.centreX() + pick.centreX()) / 2.0, PICK_BASELINE - PICK_DIAMOND_RISE,
                        PICK_DIAMOND, Palette.alpha(Palette.GOLD, PICK_DIAMOND_ALPHA));
            }
            if (pick.isVisible()) {
                before = pick;
            }
        }
    }

    /** Lays the stops of the rail: the smallest amount, every multiple of the step above it, the largest amount. */
    private void layStops(int smallest, int largest, int step) {
        this.stops.clear();
        this.stops.add(smallest);
        for (int stop = (smallest / step + 1) * step; stop < largest; stop += step) {
            this.stops.add(stop);
        }
        if (largest > smallest) {
            this.stops.add(largest);
        }
    }

    /** Works out what each pick stands for, shows the ones worth showing, and spaces them evenly about the centre. */
    private void layPicks(TableState state, int smallest, int largest) {
        int toCall = state.getCallAmount();
        int potAfterCall = state.getPot() + state.getHumanBet() + state.getOpponentBet() + toCall;
        int matched = state.getHumanBet() + toCall;
        this.pickAmounts[MIN] = smallest;
        this.pickAmounts[HALF_POT] = within(matched + potAfterCall / 2, smallest, largest);
        this.pickAmounts[POT] = within(matched + potAfterCall, smallest, largest);
        this.pickAmounts[ALL_IN] = largest;
        boolean[] shown = new boolean[PICK_NAMES.size()];
        shown[ALL_IN] = true;
        shown[MIN] = smallest < largest;
        shown[HALF_POT] = this.pickAmounts[HALF_POT] > smallest && this.pickAmounts[HALF_POT] < largest;
        shown[POT] = this.pickAmounts[POT] > smallest && this.pickAmounts[POT] < largest
                && this.pickAmounts[POT] != this.pickAmounts[HALF_POT];
        int count = 0;
        for (boolean one : shown) {
            if (one) {
                count++;
            }
        }
        int place = 0;
        for (int pick = 0; pick < shown.length; pick++) {
            TextLink link = this.picks.get(pick);
            link.setVisible(shown[pick]);
            if (shown[pick]) {
                link.setX(CENTRE_X + (place - (count - 1) / 2.0) * PICK_PITCH);
                place++;
            }
        }
    }

    /**
     * Lays the line under the picks, centred: what the arrow keys do, then
     * Enter and the word that confirms, which says whether the amount is a
     * bet or a raise, then Esc and the word that goes back. The name of a
     * key stands as close before its word as before its meaning in any line
     * of key hints.
     */
    private void layWords() {
        String word = RAISE;
        if (this.betting) {
            word = BET;
        }
        this.confirm.setText(word);
        double arrows = KeyHints.width(ARROW_KEYS, AMOUNT_WORD);
        double enter = KeyHints.width(ENTER_KEY, NO_MEANING);
        double escape = KeyHints.width(ESC_KEY, NO_MEANING);
        double confirmWidth = Type.width(word, Type.LABEL);
        double width = arrows + HINTS_GAP + enter + confirmWidth + HINTS_GAP + escape + Type.width(BACK, Type.LABEL);
        this.hintsLeft = CENTRE_X - width / 2.0;
        this.confirmKeyLeft = this.hintsLeft + arrows + HINTS_GAP;
        this.confirm.setX(this.confirmKeyLeft + enter);
        this.backKeyLeft = this.confirmKeyLeft + enter + confirmWidth + HINTS_GAP;
        this.back.setX(this.backKeyLeft + escape);
        this.confirm.setVisible(true);
        this.back.setVisible(true);
    }

    /** Sets the amount, lights the pick that stands for it, and, unless the pointer put it there, moves the diamond. */
    private void choose(int newAmount, boolean moveDiamond) {
        this.amount = newAmount;
        for (int pick = 0; pick < this.picks.size(); pick++) {
            this.picks.get(pick).setLit(this.pickAmounts[pick] == newAmount);
        }
        if (moveDiamond && this.stops.size() > 1) {
            this.rail.setValue(nearestStop(newAmount));
        }
    }

    private int nearestStop(int ofAmount) {
        int nearest = 0;
        for (int stop = 0; stop < this.stops.size(); stop++) {
            if (Math.abs(this.stops.get(stop) - ofAmount) < Math.abs(this.stops.get(nearest) - ofAmount)) {
                nearest = stop;
            }
        }
        return nearest;
    }

    private static int within(int value, int smallest, int largest) {
        return Math.max(smallest, Math.min(largest, value));
    }
}
