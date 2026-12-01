package view;

import java.awt.Color;
import java.awt.event.KeyEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import interface_adapter.ViewManagerModel;
import interface_adapter.calculate_equity.CalculateEquityController;
import interface_adapter.calculate_equity.CalculateEquityState;
import interface_adapter.calculate_equity.CalculateEquityViewModel;
import view.ui.Animator;
import view.ui.Backdrop;
import view.ui.Canvas;
import view.ui.CardArt;
import view.ui.CardButton;
import view.ui.Heading;
import view.ui.KeyHints;
import view.ui.Palette;
import view.ui.Plaque;
import view.ui.Screen;
import view.ui.SuitMark;
import view.ui.Transition;
import view.ui.Type;

/**
 * The odds screen: the user lays out a hand and sees what it is worth. There
 * are seven places, two for the hole cards and five for the community cards,
 * and under them all fifty-two faces to pick from, a row for each suit.
 *
 * <p>A click on a face, or its rank and suit typed one after the other, puts
 * the card in the next free place; a click on a filled place, or on a face
 * that is already placed, takes the card back. Backspace takes back the last
 * card, X clears the table, and Esc goes back to the menu. Whenever the
 * cards change, the use case is asked again: with two hole cards and no,
 * three, four, or five community cards it answers with the chances of
 * winning, tying, and losing, and otherwise with what is still missing.
 */
public class EquityView extends Screen {
    private static final long serialVersionUID = 1L;

    private static final String TITLE = "ODDS";
    private static final String STRAPLINE = "What is this hand worth?";
    private static final String HAND_LABEL = "YOUR HAND";
    private static final String FLOP_LABEL = "FLOP";
    private static final String TURN_LABEL = "TURN";
    private static final String RIVER_LABEL = "RIVER";
    private static final String WIN_LABEL = "WIN";
    private static final String TIE_LABEL = "TIE";
    private static final String LOSE_LABEL = "LOSE";
    private static final String CLEAR = "CLEAR";
    private static final String BACK = "BACK";
    private static final String CLEAR_KEY = "x";
    private static final String ESC_KEY = "esc";
    private static final String PROMPT = "Choose your two cards.";
    private static final String ALL_PLACED = "All seven places are taken.";
    private static final String AGAINST = "Against any two cards, ";

    private static final List<String> RANKS =
            List.of("A", "K", "Q", "J", "10", "9", "8", "7", "6", "5", "4", "3", "2");
    private static final List<String> RANK_NAMES = List.of("ace", "king", "queen", "jack", "ten", "nine", "eight",
            "seven", "six", "five", "four", "three", "two");
    private static final String SUITS = "SHDC";
    private static final List<String> SUIT_NAMES = List.of("spades", "hearts", "diamonds", "clubs");
    private static final String TEN = "10";
    private static final String ONE = "1";
    private static final int FIRST_DIGIT = 2;
    private static final int LAST_DIGIT = 9;

    private static final int HOLE_PLACES = 2;
    private static final int BOARD_PLACES = 5;
    private static final int FLOP_PLACES = 3;
    private static final int PLACES = HOLE_PLACES + BOARD_PLACES;

    private static final double LABEL_ALPHA = 0.92;
    private static final double PLACE_LABEL_BASELINE = 284.0;
    private static final double PLACES_TOP = 302.0;
    private static final double PLACE_WIDTH = 112.0;
    private static final double PLACE_GAP = 12.0;
    private static final double HAND_BOARD_GAP = 60.0;
    private static final double STREET_GAP = 32.0;

    private static final double GRID_LEFT = 214.0;
    private static final double GRID_TOP = 524.0;
    private static final double FACE_WIDTH = 74.0;
    private static final double FACE_PITCH_X = 84.0;
    private static final double FACE_PITCH_Y = 112.0;
    private static final double RANKS_BASELINE = 506.0;
    private static final double RANKS_ALPHA = 0.75;
    private static final double SUIT_X = 184.0;
    private static final double SUIT_SIZE = 19.0;
    private static final double BLACK_SUIT_ALPHA = 0.7;
    private static final double RED_SUIT_ALPHA = 0.9;

    private static final double RESULT_LEFT = 1214.0;
    private static final double RESULT_WIDTH = 546.0;
    private static final double RESULT_PITCH = 196.0;
    private static final double RESULT_LABEL_BASELINE = 322.0;
    private static final double RESULT_FIGURE_BASELINE = 384.0;
    private static final double FIGURE_ALPHA = 0.97;
    private static final double BAR_TOP = 414.0;
    private static final double BAR_HEIGHT = 3.0;
    private static final double BAR_GAP = 5.0;
    private static final double WIN_BAR_ALPHA = 0.95;
    private static final double TIE_BAR_ALPHA = 0.55;
    private static final double LOSE_BAR_ALPHA = 0.2;
    private static final double REMARK_BASELINE = 458.0;
    private static final double STAGE_ALPHA = 0.5;
    private static final double NOTICE_ALPHA = 0.88;
    private static final double MESSAGE_BASELINE = 366.0;
    private static final double MESSAGE_LINE = 38.0;
    private static final double MESSAGE_ALPHA = 0.9;
    private static final double PROMPT_ALPHA = 0.62;

    private static final double CLEAR_X = 1478.0;
    private static final double BACK_X = 1728.0;
    private static final double SEPARATOR_RADIUS = 3.2;
    private static final double SEPARATOR_ALPHA = 0.7;

    private final ViewManagerModel viewManagerModel;
    private final CalculateEquityController controller;
    private final UseCaseQueue useCases;

    private final List<CardButton> places = new ArrayList<>();
    private final Map<String, CardButton> faces = new LinkedHashMap<>();
    private final Plaque clear;
    private final Plaque back;
    private final Transition answerLight;

    private final List<String> holeCards = new ArrayList<>();
    private final List<String> boardCards = new ArrayList<>();
    private String typedRank = "";
    private String notice = "";
    private CalculateEquityState answer;
    private volatile long revision;
    // Written and read on the serial use-case queue when the presenter publishes a response.
    private long calculatingRevision;

    /**
     * Creates the odds screen.
     *
     * @param viewManagerModel says which screen is on show
     * @param viewModel the result of the last calculation
     * @param controller asks for the chances with the cards on the screen
     * @param useCases where the calls to the controller are sent
     */
    public EquityView(ViewManagerModel viewManagerModel, CalculateEquityViewModel viewModel,
                      CalculateEquityController controller, UseCaseQueue useCases) {
        super(CalculateEquityViewModel.VIEW_NAME, Backdrop.QUIET);
        this.viewManagerModel = viewManagerModel;
        this.controller = controller;
        this.useCases = useCases;

        buildPlaces();
        buildFaces();
        this.clear = addControl(new Plaque(animator(), CLEAR, CLEAR_KEY, CLEAR_X, Heading.PLAQUE_LINE,
                Plaque.STANDARD_WIDTH, this::clearAll));
        this.back = addControl(new Plaque(animator(), BACK, ESC_KEY, BACK_X, Heading.PLAQUE_LINE,
                Plaque.STANDARD_WIDTH, () -> switchTo(this.viewManagerModel, MainMenuView.VIEW_NAME)));
        this.answerLight = animator().transition(1.0, Animator.FADE_MILLIS);

        bindCardKeys();
        bindKey(KeyEvent.VK_BACK_SPACE, 0, this::takeBack);
        bindKey(KeyEvent.VK_DELETE, 0, this::takeBack);
        bindKey(KeyEvent.VK_X, 0, this.clear::activate);
        bindKey(KeyEvent.VK_ESCAPE, 0, this::escape);

        viewModel.addPropertyChangeListener(event -> {
            long request = this.calculatingRevision;
            CalculateEquityState result = (CalculateEquityState) event.getNewValue();
            runOnEventThread(() -> showAnswer(request, result));
        });
        showCards();
    }

    /**
     * Returns the ids of the hole cards on the screen, in the order of their
     * places.
     */
    public List<String> getHoleCards() {
        return List.copyOf(this.holeCards);
    }

    /**
     * Returns the ids of the community cards on the screen, in the order of
     * their places.
     */
    public List<String> getBoardCards() {
        return List.copyOf(this.boardCards);
    }

    /**
     * Returns the sentence the screen shows in place of a result: what to do
     * when no card is placed, and otherwise what the use case found missing.
     * It is empty if the screen shows a result.
     */
    public String getMessage() {
        String message = "";
        if (isEmpty()) {
            message = PROMPT;
        }
        else if (this.answer != null && !this.answer.hasResult()) {
            message = this.answer.getErrorMessage();
        }
        return message;
    }

    /**
     * Returns what the screen itself has to say about the last thing the
     * user did, such as that a card is already placed, or an empty text.
     */
    public String getNotice() {
        return this.notice;
    }

    /**
     * Returns whether the screen shows the chances of winning, tying, and
     * losing.
     */
    public boolean isShowingResult() {
        return !isEmpty() && this.answer != null && this.answer.hasResult();
    }

    /**
     * Returns the middle of a face in the grid, in design units, for a tool
     * that clicks on it.
     *
     * @param cardId the id of the card, such as "AS"
     * @return the horizontal and the vertical position
     */
    public double[] facePoint(String cardId) {
        CardButton face = this.faces.get(cardId);
        return new double[] {face.centreX(), face.centreY()};
    }

    /**
     * Returns the middle of a place, in design units, for a tool that clicks
     * on it.
     *
     * @param index the position of the place: 0 and 1 are the hole cards, 2
     *        to 6 the community cards
     * @return the horizontal and the vertical position
     */
    public double[] placePoint(int index) {
        CardButton place = this.places.get(index);
        return new double[] {place.centreX(), place.centreY()};
    }

    @Override
    protected void paintScreen(Canvas canvas) {
        Heading.paint(canvas, TITLE, STRAPLINE);
        paintPlaceLabels(canvas);
        paintGridLabels(canvas);
        if (isShowingResult()) {
            canvas.withAlpha(this.answerLight.value(), () -> paintResult(canvas, this.answer));
        }
        else {
            paintMessage(canvas);
        }
        paintRemark(canvas);
        canvas.diamond((CLEAR_X + BACK_X) / 2.0, Heading.PLAQUE_LINE, SEPARATOR_RADIUS,
                Palette.alpha(Palette.GOLD, SEPARATOR_ALPHA));
        KeyHints.paint(canvas, Heading.HINTS_LEFT, Heading.HINTS_BASELINE, 1.0,
                "A K Q J T 9 … 2", "rank", "S H D C", "suit", "BACKSPACE", "take back");
    }

    private void buildPlaces() {
        for (int i = 0; i < PLACES; i++) {
            int index = i;
            this.places.add(addControl(new CardButton(animator(), placeLeft(i), PLACES_TOP, PLACE_WIDTH,
                    () -> clearPlace(index))));
        }
    }

    private void buildFaces() {
        for (int suit = 0; suit < SUITS.length(); suit++) {
            for (int rank = 0; rank < RANKS.size(); rank++) {
                String id = RANKS.get(rank) + SUITS.charAt(suit);
                CardButton face = addControl(new CardButton(animator(), GRID_LEFT + rank * FACE_PITCH_X,
                        GRID_TOP + suit * FACE_PITCH_Y, FACE_WIDTH, () -> toggle(id)));
                face.setCard(id);
                this.faces.put(id, face);
            }
        }
    }

    /** A rank is typed as its figure or letter, T or 1 and 0 for the ten; a suit as its first letter. */
    private void bindCardKeys() {
        for (int digit = FIRST_DIGIT; digit <= LAST_DIGIT; digit++) {
            String rank = String.valueOf(digit);
            bindKey(KeyEvent.VK_0 + digit, 0, () -> typeRank(rank));
            bindKey(KeyEvent.VK_NUMPAD0 + digit, 0, () -> typeRank(rank));
        }
        bindKey(KeyEvent.VK_1, 0, () -> typeRank(ONE));
        bindKey(KeyEvent.VK_NUMPAD1, 0, () -> typeRank(ONE));
        bindKey(KeyEvent.VK_0, 0, this::typeZero);
        bindKey(KeyEvent.VK_NUMPAD0, 0, this::typeZero);
        bindKey(KeyEvent.VK_T, 0, () -> typeRank(TEN));
        bindKey(KeyEvent.VK_J, 0, () -> typeRank("J"));
        bindKey(KeyEvent.VK_Q, 0, () -> typeRank("Q"));
        bindKey(KeyEvent.VK_K, 0, () -> typeRank("K"));
        bindKey(KeyEvent.VK_A, 0, () -> typeRank("A"));
        bindKey(KeyEvent.VK_S, 0, () -> typeSuit(SuitMark.SPADES));
        bindKey(KeyEvent.VK_H, 0, () -> typeSuit(SuitMark.HEARTS));
        bindKey(KeyEvent.VK_D, 0, () -> typeSuit(SuitMark.DIAMONDS));
        bindKey(KeyEvent.VK_C, 0, () -> typeSuit(SuitMark.CLUBS));
    }

    /** Returns the left edge of a place; the flop, the turn, and the river stand a little apart. */
    private static double placeLeft(int index) {
        double left = Heading.INDENT + index * (PLACE_WIDTH + PLACE_GAP);
        if (index >= HOLE_PLACES) {
            left += HAND_BOARD_GAP - PLACE_GAP;
        }
        if (index >= HOLE_PLACES + FLOP_PLACES) {
            left += STREET_GAP - PLACE_GAP;
        }
        if (index > HOLE_PLACES + FLOP_PLACES) {
            left += STREET_GAP - PLACE_GAP;
        }
        return left;
    }

    private void paintPlaceLabels(Canvas canvas) {
        Color gold = Palette.alpha(Palette.GOLD, LABEL_ALPHA);
        canvas.text(HAND_LABEL, Type.LABEL, gold, placeLeft(0), PLACE_LABEL_BASELINE, Canvas.LEFT);
        canvas.text(FLOP_LABEL, Type.LABEL, gold, placeLeft(HOLE_PLACES), PLACE_LABEL_BASELINE, Canvas.LEFT);
        canvas.text(TURN_LABEL, Type.LABEL, gold, placeLeft(HOLE_PLACES + FLOP_PLACES), PLACE_LABEL_BASELINE,
                Canvas.LEFT);
        canvas.text(RIVER_LABEL, Type.LABEL, gold, placeLeft(PLACES - 1), PLACE_LABEL_BASELINE, Canvas.LEFT);
    }

    /** The ranks over the columns of the grid and a suit mark before each row. */
    private void paintGridLabels(Canvas canvas) {
        for (int rank = 0; rank < RANKS.size(); rank++) {
            canvas.text(RANKS.get(rank), Type.LABEL_LINING, Palette.alpha(Palette.GOLD, RANKS_ALPHA),
                    GRID_LEFT + rank * FACE_PITCH_X + FACE_WIDTH / 2.0, RANKS_BASELINE, Canvas.CENTER);
        }
        for (int suit = 0; suit < SUITS.length(); suit++) {
            char letter = SUITS.charAt(suit);
            Color color = Palette.alpha(Palette.IVORY, BLACK_SUIT_ALPHA);
            if (SuitMark.isRed(letter)) {
                color = Palette.alpha(Palette.ROSE, RED_SUIT_ALPHA);
            }
            SuitMark.paint(canvas, letter, SUIT_X, GRID_TOP + suit * FACE_PITCH_Y
                    + FACE_WIDTH * CardArt.ASPECT / 2.0, SUIT_SIZE, color);
        }
    }

    /** Three figures, win, tie, and lose, over a hairline bar in three parts. */
    private void paintResult(Canvas canvas, CalculateEquityState result) {
        String[] labels = {WIN_LABEL, TIE_LABEL, LOSE_LABEL};
        String[] figures = {result.getWinText(), result.getTieText(), result.getLoseText()};
        for (int i = 0; i < labels.length; i++) {
            double x = RESULT_LEFT + i * RESULT_PITCH;
            canvas.text(labels[i], Type.LABEL, Palette.alpha(Palette.GOLD, LABEL_ALPHA), x, RESULT_LABEL_BASELINE,
                    Canvas.LEFT);
            canvas.text(figures[i], Type.FIGURE_MEDIUM, Palette.alpha(Palette.IVORY, FIGURE_ALPHA), x,
                    RESULT_FIGURE_BASELINE, Canvas.LEFT);
        }
        paintBar(canvas, result);
    }

    /**
     * The line under the result: what the screen has to say about the last
     * thing the user did, or else what the result stands for.
     */
    private void paintRemark(Canvas canvas) {
        if (!this.notice.isEmpty()) {
            canvas.text(this.notice, Type.REMARK, Palette.alpha(Palette.IVORY, NOTICE_ALPHA), RESULT_LEFT,
                    REMARK_BASELINE, Canvas.LEFT);
        }
        else if (isShowingResult()) {
            String street = this.answer.getSituation().toLowerCase(Locale.ROOT);
            canvas.text(AGAINST + street + ".", Type.REMARK,
                    Palette.alpha(Palette.IVORY, STAGE_ALPHA * this.answerLight.value()), RESULT_LEFT,
                    REMARK_BASELINE, Canvas.LEFT);
        }
    }

    /**
     * The bar: gold for winning, pale for tying, faint for losing, each as
     * long as its chance, with a small gap between them. A chance of nothing
     * has no part in the bar.
     */
    private void paintBar(Canvas canvas, CalculateEquityState result) {
        double[] shares = {result.getWin(), result.getTie(), result.getLose()};
        Color[] colors = {
            Palette.alpha(Palette.GOLD, WIN_BAR_ALPHA),
            Palette.alpha(Palette.IVORY, TIE_BAR_ALPHA),
            Palette.alpha(Palette.IVORY, LOSE_BAR_ALPHA)};
        int parts = 0;
        double whole = 0.0;
        for (double share : shares) {
            if (share > 0.0) {
                parts++;
                whole += share;
            }
        }
        double length = RESULT_WIDTH - BAR_GAP * Math.max(0, parts - 1);
        double x = RESULT_LEFT;
        for (int i = 0; i < shares.length; i++) {
            if (shares[i] > 0.0) {
                double width = length * shares[i] / whole;
                canvas.fill(new Rectangle2D.Double(x, BAR_TOP, width, BAR_HEIGHT), colors[i]);
                x += width + BAR_GAP;
            }
        }
    }

    /** What the screen says while there is no result: a prompt, or what the use case found missing. */
    private void paintMessage(Canvas canvas) {
        Color color = Palette.alpha(Palette.IVORY, PROMPT_ALPHA);
        if (!isEmpty()) {
            color = Palette.alpha(Palette.ROSE, MESSAGE_ALPHA * this.answerLight.value());
        }
        double baseline = MESSAGE_BASELINE;
        for (String line : Type.wrap(getMessage(), Type.CAPTION, RESULT_WIDTH)) {
            canvas.text(line, Type.CAPTION, color, RESULT_LEFT, baseline, Canvas.LEFT);
            baseline += MESSAGE_LINE;
        }
    }

    private boolean isEmpty() {
        return this.holeCards.isEmpty() && this.boardCards.isEmpty();
    }

    private boolean isPlaced(String cardId) {
        return this.holeCards.contains(cardId) || this.boardCards.contains(cardId);
    }

    /** A click on a face: the card goes to the next free place, or comes back if it is placed. */
    private void toggle(String cardId) {
        this.typedRank = "";
        if (isPlaced(cardId)) {
            this.holeCards.remove(cardId);
            this.boardCards.remove(cardId);
            cardsChanged();
        }
        else {
            place(cardId);
        }
    }

    private void place(String cardId) {
        if (this.holeCards.size() < HOLE_PLACES) {
            this.holeCards.add(cardId);
            cardsChanged();
        }
        else if (this.boardCards.size() < BOARD_PLACES) {
            this.boardCards.add(cardId);
            cardsChanged();
        }
        else {
            updateNotice(ALL_PLACED);
        }
    }

    /** A click on a place: its card comes back, and the cards after it move up. */
    private void clearPlace(int index) {
        this.typedRank = "";
        if (index < HOLE_PLACES && index < this.holeCards.size()) {
            this.holeCards.remove(index);
            cardsChanged();
        }
        else if (index >= HOLE_PLACES && index - HOLE_PLACES < this.boardCards.size()) {
            this.boardCards.remove(index - HOLE_PLACES);
            cardsChanged();
        }
    }

    private void clearAll() {
        this.typedRank = "";
        this.holeCards.clear();
        this.boardCards.clear();
        cardsChanged();
    }

    /** Backspace: a typed rank goes first, then the last card that was placed. */
    private void takeBack() {
        if (!this.typedRank.isEmpty()) {
            this.typedRank = "";
            updateNotice("");
        }
        else if (!this.boardCards.isEmpty()) {
            this.boardCards.remove(this.boardCards.size() - 1);
            cardsChanged();
        }
        else if (!this.holeCards.isEmpty()) {
            this.holeCards.remove(this.holeCards.size() - 1);
            cardsChanged();
        }
    }

    /** Esc: a typed rank is dropped; with nothing typed, the screen goes back to the menu. */
    private void escape() {
        if (this.typedRank.isEmpty()) {
            this.back.activate();
        }
        else {
            this.typedRank = "";
            updateNotice("");
        }
    }

    private void typeRank(String rank) {
        if (this.holeCards.size() + this.boardCards.size() >= PLACES) {
            this.typedRank = "";
            updateNotice(ALL_PLACED);
        }
        else {
            this.typedRank = rank;
            String question = "";
            if (!ONE.equals(rank)) {
                question = "The " + RANK_NAMES.get(RANKS.indexOf(rank)) + " of which suit? S, H, D, or C.";
            }
            updateNotice(question);
        }
    }

    /** A zero only means something after a one: together they are the ten. */
    private void typeZero() {
        if (ONE.equals(this.typedRank)) {
            typeRank(TEN);
        }
    }

    private void typeSuit(char suit) {
        if (RANKS.contains(this.typedRank)) {
            String rank = this.typedRank;
            String cardId = rank + suit;
            this.typedRank = "";
            if (isPlaced(cardId)) {
                updateNotice("The " + RANK_NAMES.get(RANKS.indexOf(rank)) + " of "
                        + SUIT_NAMES.get(SUITS.indexOf(suit)) + " is already placed.");
            }
            else {
                place(cardId);
            }
        }
    }

    private void updateNotice(String message) {
        this.notice = message;
        showCards();
        repaint();
    }

    /** Queue only changed hands and discard calculations superseded by a later edit. */
    private void cardsChanged() {
        long request = ++this.revision;
        this.answer = null;
        updateNotice("");
        if (!isEmpty()) {
            List<String> hole = List.copyOf(this.holeCards);
            List<String> board = List.copyOf(this.boardCards);
            this.useCases.submit(() -> {
                if (request == this.revision) {
                    this.calculatingRevision = request;
                    this.controller.execute(hole, board);
                }
            });
        }
    }

    /** Puts the cards in their places, dims the placed faces, and marks where a typed rank will go. */
    private void showCards() {
        int next = HOLE_PLACES + this.boardCards.size();
        if (this.holeCards.size() < HOLE_PLACES) {
            next = this.holeCards.size();
        }
        for (int i = 0; i < PLACES; i++) {
            CardButton place = this.places.get(i);
            place.setCard(cardIn(i));
            String mark = "";
            if (i == next) {
                mark = this.typedRank;
            }
            place.setMark(mark, Type.FIGURE_LARGE);
            place.setLit(i == next && !this.typedRank.isEmpty());
        }
        for (Map.Entry<String, CardButton> face : this.faces.entrySet()) {
            String id = face.getKey();
            face.getValue().setDimmed(isPlaced(id));
            String rank = id.substring(0, id.length() - 1);
            face.getValue().setLit(rank.equals(this.typedRank) && !isPlaced(id));
        }
        this.clear.setEnabled(!isEmpty() || !this.typedRank.isEmpty());
    }

    private String cardIn(int place) {
        String id = "";
        if (place < HOLE_PLACES && place < this.holeCards.size()) {
            id = this.holeCards.get(place);
        }
        else if (place >= HOLE_PLACES && place - HOLE_PLACES < this.boardCards.size()) {
            id = this.boardCards.get(place - HOLE_PLACES);
        }
        return id;
    }

    /** Applies a completed calculation only while the chosen cards still match its request. */
    private void showAnswer(long request, CalculateEquityState state) {
        if (request == this.revision) {
            this.answer = state;
            this.answerLight.jumpTo(0.0);
            this.answerLight.setTarget(1.0);
            repaint();
        }
    }
}
