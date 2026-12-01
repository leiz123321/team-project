package view;

import java.awt.Color;
import java.awt.Font;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import interface_adapter.ViewManagerModel;
import interface_adapter.view_history.HandDetailView;
import interface_adapter.view_history.HandPlayerView;
import interface_adapter.view_history.HandStreetView;
import interface_adapter.view_history.HandSummaryView;
import interface_adapter.view_history.ViewHistoryController;
import interface_adapter.view_history.ViewHistoryState;
import interface_adapter.view_history.ViewHistoryViewModel;
import view.ui.Animator;
import view.ui.Backdrop;
import view.ui.Canvas;
import view.ui.CardArt;
import view.ui.Heading;
import view.ui.KeyHints;
import view.ui.Palette;
import view.ui.Plaque;
import view.ui.QuietList;
import view.ui.Screen;
import view.ui.Transition;
import view.ui.Type;

/**
 * The screen where the user looks through the hands that have been played.
 * On the left is the list, newest first: when each hand was played, how it
 * went, and the chips won or lost. On the right is the chosen hand: both
 * players' hole cards and the community cards as small pictures, what
 * happened street by street, and the outcome.
 *
 * <p>Up and Down, Page Up and Page Down, and Home and End move through the
 * list; the mouse wheel scrolls it and a click chooses a hand. Esc goes back
 * to the menu. When no hand has been played, the screen says so in one line.
 */
public class HistoryView extends Screen {
    private static final long serialVersionUID = 1L;

    private static final String TITLE = "HISTORY";
    private static final String STRAPLINE = "Every hand, as it fell.";
    private static final String PLAYED_LABEL = "PLAYED";
    private static final String RESULT_LABEL = "RESULT";
    private static final String CHIPS_LABEL = "CHIPS";
    private static final String BOARD_LABEL = "BOARD";
    private static final String BACK = "BACK";
    private static final String ESC_KEY = "esc";
    private static final String NO_REQUEST = "";

    private static final double LIST_LEFT = 146.0;
    private static final double LIST_TOP = 306.0;
    private static final double LIST_WIDTH = 560.0;
    private static final double LIST_HEIGHT = 660.0;
    private static final double ROW_HEIGHT = 60.0;
    private static final double ROW_BASELINE = 38.5;
    private static final double DATE_INSET = 44.0;
    private static final double RESULT_INSET = 296.0;
    private static final double CHIPS_INSET = 24.0;
    private static final double COLUMNS_BASELINE = 286.0;
    private static final double LABEL_ALPHA = 0.92;
    private static final double ROW_REST = 0.6;
    private static final double ROW_LIT = 0.98;
    private static final double WON_ALPHA = 0.95;
    private static final double LOST_ALPHA = 0.5;
    private static final double SPLIT_ALPHA = 0.72;

    private static final double DETAIL_LEFT = 820.0;
    private static final double DETAIL_RIGHT = 1774.0;
    private static final double GROUP_LABEL_BASELINE = 338.0;
    private static final double CARDS_TOP = 356.0;
    private static final double CARD_WIDTH = 84.0;
    private static final double CARD_GAP = 10.0;
    private static final double GROUP_GAP = 46.0;
    private static final int BOARD_SIZE = 5;
    private static final double CHANGE_GAP = 14.0;
    private static final double CHANGE_ALPHA = 0.72;
    private static final double PLACE_ALPHA = 0.55;
    private static final double STORY_TOP = 548.0;
    private static final double STORY_BOTTOM = 884.0;
    private static final double STORY_INDENT = 170.0;
    private static final double STORY_ALPHA = 0.8;
    private static final double LINE_HEIGHT = 1.5;
    private static final double BLOCK_GAP = 0.62;
    private static final double SENTENCE_GAP = 1.4;
    private static final double DOT_RADIUS = 0.105;
    private static final double DOT_RISE = 0.26;
    private static final double DOT_ALPHA = 0.6;
    private static final double[] STORY_SIZES = {22.0, 20.5, 19.0, 17.5, 16.0};
    private static final double OUTCOME_RULE_GAP = 0.5;
    private static final double OUTCOME_RULE_LENGTH = 420.0;
    private static final double OUTCOME_RULE_ALPHA = 0.45;
    private static final double OUTCOME_DROP = 46.0;
    private static final double OUTCOME_ALPHA = 0.94;

    private static final double EMPTY_X = 960.0;
    private static final double EMPTY_BASELINE = 560.0;
    private static final double EMPTY_ALPHA = 0.8;
    private static final double BACK_X = 1728.0;

    private final ViewManagerModel viewManagerModel;
    private final ViewHistoryViewModel viewModel;
    private final ViewHistoryController controller;
    private final UseCaseQueue useCases;
    private final QuietList list;
    private final Plaque back;
    private final Transition detailLight;

    private List<HandSummaryView> hands = List.of();
    private HandDetailView detail;
    private String requestedId = NO_REQUEST;
    private String emptyMessage = "";

    /**
     * Creates the history screen.
     *
     * @param viewManagerModel says which screen is on show
     * @param viewModel the past hands as the use case reports them
     * @param controller asks for the list of hands and for one hand in full
     * @param useCases where the calls to the controller are sent
     */
    public HistoryView(ViewManagerModel viewManagerModel, ViewHistoryViewModel viewModel,
                       ViewHistoryController controller, UseCaseQueue useCases) {
        super(ViewHistoryViewModel.VIEW_NAME, Backdrop.QUIET);
        this.viewManagerModel = viewManagerModel;
        this.viewModel = viewModel;
        this.controller = controller;
        this.useCases = useCases;

        this.list = addControl(new QuietList(animator(), LIST_LEFT, LIST_TOP, LIST_WIDTH, LIST_HEIGHT, ROW_HEIGHT));
        this.list.setRowPainter(this::paintRow);
        this.list.onSelect(this::request);
        this.back = addControl(new Plaque(animator(), BACK, ESC_KEY, BACK_X, Heading.PLAQUE_LINE,
                Plaque.STANDARD_WIDTH, () -> switchTo(this.viewManagerModel, MainMenuView.VIEW_NAME)));
        this.detailLight = animator().transition(0.0, Animator.FADE_MILLIS);

        bindKey(KeyEvent.VK_UP, 0, () -> this.list.moveSelection(-1));
        bindKey(KeyEvent.VK_DOWN, 0, () -> this.list.moveSelection(1));
        bindKey(KeyEvent.VK_PAGE_UP, 0, () -> this.list.moveSelection(-this.list.pageSize()));
        bindKey(KeyEvent.VK_PAGE_DOWN, 0, () -> this.list.moveSelection(this.list.pageSize()));
        bindKey(KeyEvent.VK_HOME, 0, () -> this.list.select(0));
        bindKey(KeyEvent.VK_END, 0, () -> this.list.select(this.list.getRowCount() - 1));
        bindKey(KeyEvent.VK_ESCAPE, 0, this.back::activate);

        whenChanged(viewModel, this::showState);
    }

    /**
     * Asks for the list of hands again and opens on the newest hand.
     */
    @Override
    public void onShow() {
        this.detail = null;
        this.requestedId = NO_REQUEST;
        this.detailLight.jumpTo(0.0);
        this.list.setSelected(0);
        this.useCases.submit(this.controller::execute);
    }

    /**
     * Returns how many hands the list shows.
     */
    public int getHandCount() {
        return this.hands.size();
    }

    /**
     * Returns the position in the list of the chosen hand, from 0 for the
     * newest.
     */
    public int getSelectedIndex() {
        return this.list.getSelected();
    }

    /**
     * Returns the id of the hand whose details are on show, or an empty text
     * if none are.
     */
    public String getShownHandId() {
        String id = "";
        if (this.detail != null) {
            id = this.detail.getId();
        }
        return id;
    }

    /**
     * Returns the middle of a line of the list as it is placed now, in design
     * units, for a tool that clicks on it.
     *
     * @param index the position of the hand in the list, from 0
     * @return the horizontal and the vertical position
     */
    public double[] rowPoint(int index) {
        return new double[] {LIST_LEFT + LIST_WIDTH / 2.0, this.list.middleOf(index)};
    }

    @Override
    protected void paintScreen(Canvas canvas) {
        Heading.paint(canvas, TITLE, STRAPLINE);
        if (this.hands.isEmpty()) {
            canvas.text(this.emptyMessage, Type.CAPTION, Palette.alpha(Palette.IVORY, EMPTY_ALPHA), EMPTY_X,
                    EMPTY_BASELINE, Canvas.CENTER);
            KeyHints.paint(canvas, Heading.HINTS_LEFT, Heading.HINTS_BASELINE, 1.0, "ESC", "back to the menu");
        }
        else {
            paintColumns(canvas);
            if (this.detail != null) {
                canvas.withAlpha(this.detailLight.value(), () -> paintDetail(canvas, this.detail));
            }
            KeyHints.paint(canvas, Heading.HINTS_LEFT, Heading.HINTS_BASELINE, 1.0,
                    "" + KeyHints.UP + ' ' + KeyHints.DOWN, "hand", "PAGE UP  PAGE DOWN", "page",
                    "HOME  END", "newest, oldest");
        }
    }

    @Override
    protected void wheelTurned(double notches) {
        this.list.scrollBy(notches);
    }

    /** The headings of the list's columns. */
    private void paintColumns(Canvas canvas) {
        Color gold = Palette.alpha(Palette.GOLD, LABEL_ALPHA);
        canvas.text(PLAYED_LABEL, Type.LABEL, gold, LIST_LEFT + DATE_INSET, COLUMNS_BASELINE, Canvas.LEFT);
        canvas.text(RESULT_LABEL, Type.LABEL, gold, LIST_LEFT + RESULT_INSET, COLUMNS_BASELINE, Canvas.LEFT);
        canvas.text(CHIPS_LABEL, Type.LABEL, gold, LIST_LEFT + LIST_WIDTH - CHIPS_INSET, COLUMNS_BASELINE,
                Canvas.RIGHT);
    }

    /** One line of the list: the date, the result as a word, and the chips with their sign. */
    private void paintRow(Canvas canvas, int index, Rectangle2D bounds, double light, double alpha) {
        HandSummaryView hand = this.hands.get(index);
        double baseline = bounds.getY() + ROW_BASELINE;
        Color ink = Palette.alpha(Palette.mix(Palette.IVORY, Palette.WARM_WHITE, light),
                (ROW_REST + (ROW_LIT - ROW_REST) * light) * alpha);
        canvas.text(hand.getPlayedAtText(), Type.FIGURE_TEXT, ink, bounds.getX() + DATE_INSET, baseline,
                Canvas.LEFT);
        canvas.text(hand.getResult(), Type.LABEL, resultColor(hand.getResult(), alpha),
                bounds.getX() + RESULT_INSET, baseline, Canvas.LEFT);
        canvas.text(hand.getChipChangeText(), Type.FIGURE_SMALL, ink, bounds.getMaxX() - CHIPS_INSET, baseline,
                Canvas.RIGHT);
    }

    private static Color resultColor(String result, double alpha) {
        Color color = Palette.alpha(Palette.IVORY, SPLIT_ALPHA * alpha);
        if (HandSummaryView.WON.equals(result)) {
            color = Palette.alpha(Palette.GOLD, WON_ALPHA * alpha);
        }
        else if (HandSummaryView.LOST.equals(result)) {
            color = Palette.alpha(Palette.IVORY, LOST_ALPHA * alpha);
        }
        return color;
    }

    /** The chosen hand: when, the cards, the story street by street, and the outcome. */
    private void paintDetail(Canvas canvas, HandDetailView hand) {
        canvas.text(hand.getPlayedAtText(), Type.LABEL_LINING, Palette.alpha(Palette.GOLD, LABEL_ALPHA),
                DETAIL_LEFT, COLUMNS_BASELINE, Canvas.LEFT);
        double x = DETAIL_LEFT;
        for (HandPlayerView player : hand.getPlayers()) {
            x = paintPlayer(canvas, player, x) + GROUP_GAP;
        }
        paintBoard(canvas, hand.getBoardCardIds(), x);
        Font font = storyFont(hand.getStreets());
        double bottom = paintStory(canvas, hand.getStreets(), font, true);
        paintOutcome(canvas, hand.getOutcomeText(), bottom);
    }

    /** A player's name, what the hand did to their chips, and their two cards. Returns the right edge. */
    private double paintPlayer(Canvas canvas, HandPlayerView player, double x) {
        double width = canvas.text(player.getName().toUpperCase(Locale.ROOT), Type.LABEL,
                Palette.alpha(Palette.GOLD, LABEL_ALPHA), x, GROUP_LABEL_BASELINE, Canvas.LEFT);
        canvas.text(player.getChipChangeText(), Type.LABEL_LINING, Palette.alpha(Palette.IVORY, CHANGE_ALPHA),
                x + width + CHANGE_GAP, GROUP_LABEL_BASELINE, Canvas.LEFT);
        double cardX = x;
        for (String id : player.getCardIds()) {
            CardArt.paint(canvas, id, cardX, CARDS_TOP, CARD_WIDTH, 1.0);
            cardX += CARD_WIDTH + CARD_GAP;
        }
        return Math.max(cardX - CARD_GAP, x + 2.0 * CARD_WIDTH + CARD_GAP);
    }

    /** The community cards that were revealed, and empty places for those that never were. */
    private void paintBoard(Canvas canvas, List<String> cardIds, double x) {
        canvas.text(BOARD_LABEL, Type.LABEL, Palette.alpha(Palette.GOLD, LABEL_ALPHA), x, GROUP_LABEL_BASELINE,
                Canvas.LEFT);
        for (int i = 0; i < BOARD_SIZE; i++) {
            double cardX = x + i * (CARD_WIDTH + CARD_GAP);
            if (i < cardIds.size()) {
                CardArt.paint(canvas, cardIds.get(i), cardX, CARDS_TOP, CARD_WIDTH, 1.0);
            }
            else {
                CardArt.paintPlace(canvas, cardX, CARDS_TOP, CARD_WIDTH, 0.0, PLACE_ALPHA);
            }
        }
    }

    /** Returns the largest font at which the whole story fits above the outcome. */
    private Font storyFont(List<HandStreetView> streets) {
        Font chosen = Type.resized(Type.PROSE, STORY_SIZES[STORY_SIZES.length - 1]);
        boolean found = false;
        for (int i = 0; i < STORY_SIZES.length && !found; i++) {
            Font font = Type.resized(Type.PROSE, STORY_SIZES[i]);
            if (paintStory(null, streets, font, false) <= STORY_BOTTOM) {
                chosen = font;
                found = true;
            }
        }
        return chosen;
    }

    /**
     * Sets the story of the hand: for each street its name in small capitals
     * and, beside it, what happened, sentence after sentence with a small
     * gold diamond between them. A sentence is never broken; it moves to the
     * next line whole.
     *
     * @param canvas the painter; not used when only measuring
     * @param streets the streets of the hand, in order
     * @param font the font of the sentences
     * @param paint false to measure only
     * @return the height at which the story ends
     */
    private double paintStory(Canvas canvas, List<HandStreetView> streets, Font font, boolean paint) {
        double size = font.getSize2D();
        double lineHeight = size * LINE_HEIGHT;
        double left = DETAIL_LEFT + STORY_INDENT;
        double baseline = STORY_TOP;
        for (HandStreetView street : streets) {
            if (paint) {
                canvas.text(street.getTitle().toUpperCase(Locale.ROOT), Type.LABEL,
                        Palette.alpha(Palette.GOLD, LABEL_ALPHA), DETAIL_LEFT, baseline, Canvas.LEFT);
            }
            double pen = left;
            for (String sentence : street.getLines()) {
                double width = Type.width(sentence, font);
                if (pen > left && pen + size * SENTENCE_GAP + width > DETAIL_RIGHT) {
                    baseline += lineHeight;
                    pen = left;
                }
                if (pen > left) {
                    if (paint) {
                        canvas.diamond(pen + size * SENTENCE_GAP / 2.0, baseline - size * DOT_RISE,
                                size * DOT_RADIUS, Palette.alpha(Palette.GOLD, DOT_ALPHA));
                    }
                    pen += size * SENTENCE_GAP;
                }
                if (paint) {
                    canvas.text(sentence, font, Palette.alpha(Palette.IVORY, STORY_ALPHA), pen, baseline,
                            Canvas.LEFT);
                }
                pen += width;
            }
            baseline += lineHeight + size * BLOCK_GAP;
        }
        return baseline - lineHeight;
    }

    /** How the hand ended for the human, under a short hairline. */
    private void paintOutcome(Canvas canvas, String outcome, double storyBottom) {
        double ruleY = storyBottom + Type.PROSE.getSize2D() * OUTCOME_RULE_GAP;
        canvas.rule(DETAIL_LEFT, DETAIL_LEFT + OUTCOME_RULE_LENGTH, ruleY, Palette.GOLD, OUTCOME_RULE_ALPHA, false);
        canvas.text(outcome, Type.CAPTION, Palette.alpha(Palette.IVORY, OUTCOME_ALPHA), DETAIL_LEFT,
                ruleY + OUTCOME_DROP, Canvas.LEFT);
    }

    /** Takes over what the use case reported: the list, and the chosen hand if it is the one asked for. */
    private void showState() {
        ViewHistoryState state = this.viewModel.getState();
        this.hands = new ArrayList<>(state.getHands());
        this.list.setRowCount(this.hands.size());
        this.emptyMessage = state.getErrorMessage();
        if (this.hands.isEmpty()) {
            this.detail = null;
        }
        else if (state.hasSelectedHand()) {
            HandDetailView selected = state.getSelectedHand();
            if (selected.getId().equals(this.hands.get(this.list.getSelected()).getId())) {
                if (this.detail == null || !this.detail.getId().equals(selected.getId())) {
                    this.detailLight.jumpTo(0.0);
                    this.detailLight.setTarget(1.0);
                }
                this.detail = selected;
            }
        }
        else {
            request(this.list.getSelected());
        }
    }

    /** Asks for a hand in full, unless that is the hand asked for last. */
    private void request(int index) {
        String id = this.hands.get(index).getId();
        if (!id.equals(this.requestedId)) {
            this.requestedId = id;
            this.useCases.submit(() -> this.controller.execute(id));
        }
    }
}
