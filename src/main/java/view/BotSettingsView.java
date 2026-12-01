package view;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import interface_adapter.ViewManagerModel;
import interface_adapter.configure_bot.ConfigureBotController;
import interface_adapter.configure_bot.ConfigureBotViewModelListener;
import interface_adapter.configure_bot.ConfigureState;
import interface_adapter.configure_bot.ProviderSettingsViewModel;
import interface_adapter.configure_bot.ConfigureBotViewModel;
import view.ui.Animator;
import view.ui.Backdrop;
import view.ui.Canvas;
import view.ui.Heading;
import view.ui.ItemList;
import view.ui.KeyHints;
import view.ui.Palette;
import view.ui.Plaque;
import view.ui.RailSlider;
import view.ui.Screen;
import view.ui.TextLink;
import view.ui.Transition;
import view.ui.Type;

/**
 * The screen where the user sets how the computer opponent plays: one of the
 * playing styles, each with a line about it, and how aggressive it is, on a
 * rail from 0 to 100 percent with a word that changes with the value. A line
 * says who will make the opponent's decisions: a language model, or the
 * built-in opponent.
 *
 * <p>Up and Down choose the style, Left and Right move the rail (ten at a
 * time with Shift), Enter saves, and Esc goes back to the menu. The settings
 * shown when the screen opens are the saved ones. A confirmation stays
 * visible until the next edit. P opens the provider and API key controls.
 */
public class BotSettingsView extends Screen implements ConfigureBotViewModelListener {
    private static final long serialVersionUID = 1L;

    private static final String TITLE = "OPPONENT";
    private static final String STRAPLINE = "How the house plays.";
    private static final String STYLE_LABEL = "STYLE";
    private static final String AGGRESSION_LABEL = "AGGRESSION";
    private static final String PLAYED_BY_LABEL = "PLAYED BY";
    private static final String BUILT_IN = "The built-in opponent.";
    private static final String SAVE = "SAVE";
    private static final String BACK = "BACK";
    private static final String ENTER_KEY = "enter";
    private static final String ESC_KEY = "esc";
    private static final String PERCENT_SIGN = "%";
    private static final String[] PROFILE_HINTS = {"↑ ↓", "style", "← →", "aggression", "SHIFT", "ten at a time"};
    private static final String[] PROVIDER_HINTS = {"↑ ↓", "style", "← →", "aggression", "SHIFT", "ten at a time",
            "P", "provider"};

    private static final int MOST_AGGRESSIVE = 100;
    private static final int BIG_STEP = 10;

    private static final double LABEL_ALPHA = 0.92;
    private static final double STYLE_LABEL_BASELINE = 316.0;
    private static final double FIRST_STYLE_BASELINE = 378.0;
    private static final double STYLE_PITCH = 60.0;
    private static final double STYLE_RISE = 10.0;
    private static final double AGGRESSION_LABEL_BASELINE = 664.0;
    private static final double FIGURE_BASELINE = 738.0;
    private static final double FIGURE_ALPHA = 0.98;
    private static final double PHRASE_GAP = 26.0;
    private static final double PHRASE_ALPHA = 0.7;
    private static final double RAIL_LEFT = 212.0;
    private static final double RAIL_RIGHT = 1012.0;
    private static final double RAIL_Y = 792.0;
    private static final double PLAYED_BY_BASELINE = 880.0;
    private static final double STATUS_BASELINE = 918.0;
    private static final double STATUS_ALPHA = 0.62;
    private static final double SAVE_X = 1478.0;
    private static final double BACK_X = 1728.0;
    private static final double SEPARATOR_RADIUS = 3.2;
    private static final double SEPARATOR_ALPHA = 0.7;
    private static final double MESSAGE_RIGHT = 1330.0;
    private static final double MESSAGE_DROP = 9.0;
    private static final double MESSAGE_ALPHA = 0.9;

    private final ViewManagerModel viewManagerModel;
    private final ConfigureBotViewModel viewModel;
    private final ConfigureBotController controller;
    private final UseCaseQueue useCases;
    private final List<String> availableStyles;
    private final ProviderSettingsViewModel providerModel;

    private final ItemList styles;
    private final RailSlider rail;
    private final Plaque save;
    private final Plaque back;
    private final Transition savedLight;
    private final Transition errorLight;

    private List<String> styleNames = new ArrayList<>();
    private String savedStyle = "";
    private double savedAggression;
    private double chosenAggression;
    private boolean loaded;
    private boolean returningFromProvider;
    private String errorMessage = "";

    /**
     * Creates the settings screen.
     *
     * @param viewManagerModel says which screen is on show
     * @param viewModel the opponent's settings as the use case reports them
     * @param controller loads and saves the settings
     * @param useCases where the calls to the controller are sent
     * @param availableStyles the playing styles supported by the team backend
     * @param providerModel the available language model configuration, or null for a built-in opponent
     */
    public BotSettingsView(ViewManagerModel viewManagerModel, ConfigureBotViewModel viewModel,
                           ConfigureBotController controller, UseCaseQueue useCases, List<String> availableStyles,
                           ProviderSettingsViewModel providerModel) {
        super(ConfigureBotViewModel.VIEW_NAME, Backdrop.QUIET);
        this.viewManagerModel = viewManagerModel;
        this.viewModel = viewModel;
        this.controller = controller;
        this.useCases = useCases;
        this.availableStyles = List.copyOf(availableStyles);
        this.providerModel = providerModel;

        this.styles = addControl(new ItemList(animator(), Heading.INDENT, FIRST_STYLE_BASELINE, STYLE_PITCH,
                Type.CHOICE, Type.CHOICE_NOTE, false));
        this.styles.onChoose(index -> edited());
        this.rail = addControl(new RailSlider(animator(), RAIL_LEFT, RAIL_RIGHT, RAIL_Y, 0, MOST_AGGRESSIVE));
        this.rail.onChange(value -> {
            this.chosenAggression = value / 100.0;
            edited();
        });
        this.save = addControl(new Plaque(animator(), SAVE, ENTER_KEY, SAVE_X, Heading.PLAQUE_LINE,
                Plaque.STANDARD_WIDTH, this::save));
        this.back = addControl(new Plaque(animator(), BACK, ESC_KEY, BACK_X, Heading.PLAQUE_LINE,
                Plaque.STANDARD_WIDTH, this::goBack));
        this.savedLight = animator().transition(0.0, Animator.FADE_MILLIS);
        this.errorLight = animator().transition(0.0, Animator.FADE_MILLIS);

        bindKey(KeyEvent.VK_UP, 0, () -> this.styles.moveChoice(-1));
        bindKey(KeyEvent.VK_DOWN, 0, () -> this.styles.moveChoice(1));
        bindKey(KeyEvent.VK_LEFT, 0, () -> this.rail.step(-1));
        bindKey(KeyEvent.VK_RIGHT, 0, () -> this.rail.step(1));
        bindKey(KeyEvent.VK_LEFT, InputEvent.SHIFT_DOWN_MASK, () -> this.rail.step(-BIG_STEP));
        bindKey(KeyEvent.VK_RIGHT, InputEvent.SHIFT_DOWN_MASK, () -> this.rail.step(BIG_STEP));
        bindKey(KeyEvent.VK_ENTER, 0, this.save::activate);
        bindKey(KeyEvent.VK_ESCAPE, 0, this.back::activate);

        if (providerModel != null) {
            TextLink providerLink = addControl(new TextLink(animator(), "PROVIDER & API KEY", Type.LABEL,
                    RAIL_RIGHT, PLAYED_BY_BASELINE, Canvas.RIGHT, 0.92, this::openProvider));
            bindKey(KeyEvent.VK_P, 0, providerLink::activate);
            providerModel.addPropertyChangeListener(event -> runOnEventThread(this::repaint));
        }
        viewModel.addListener(this);
        this.save.setEnabled(false);
    }

    /**
     * Asks for the saved settings, so that the screen opens on what is in
     * force and not on something that was left unsaved earlier.
     */
    @Override
    public void onShow() {
        if (returningFromProvider) {
            returningFromProvider = false;
            return;
        }
        loaded = false;
        save.setEnabled(false);
        useCases.submit(controller::load);
    }

    /**
     * Returns the name of the style that is chosen on the screen, saved or
     * not; empty before the settings have been loaded.
     */
    public String getChosenStyle() {
        String style = "";
        if (this.loaded && !this.styleNames.isEmpty()) {
            style = this.styleNames.get(this.styles.getChosen());
        }
        return style;
    }

    /**
     * Returns the aggression that is set on the rail, saved or not, in
     * percent.
     */
    public int getChosenAggression() {
        return this.rail.getValue();
    }

    /**
     * Returns whether the screen shows settings that differ from the saved
     * ones, so that SAVE is enabled.
     */
    public boolean hasUnsavedChanges() {
        return this.loaded && !this.styleNames.isEmpty()
                && (!getChosenStyle().equals(this.savedStyle) || this.chosenAggression != this.savedAggression);
    }

    /**
     * Returns whether the confirmation of a save is on show.
     */
    public boolean isShowingSaved() {
        return this.savedLight.getTarget() > 0.0;
    }

    /**
     * Returns the sentence on show that says why the last save failed, or an
     * empty text if none is on show.
     */
    public String getShownError() {
        String shown = "";
        if (this.errorLight.getTarget() > 0.0) {
            shown = this.errorMessage;
        }
        return shown;
    }

    /**
     * Returns where on the rail a value sits, in design units, for a tool
     * that clicks on it.
     *
     * @param percent the aggression, from 0 to 100
     * @return the horizontal and the vertical position
     */
    public double[] railPoint(int percent) {
        return new double[] {this.rail.xOf(percent), this.rail.getY()};
    }

    /**
     * Returns the middle of the line of a style, in design units, for a tool
     * that clicks on it.
     *
     * @param index the position of the style, from 0 at the top
     * @return the horizontal and the vertical position
     */
    public double[] stylePoint(int index) {
        return new double[] {Heading.INDENT + STYLE_PITCH, this.styles.baselineOf(index) - STYLE_RISE};
    }

    /**
     * Returns the middle of the SAVE plaque, in design units, for a tool
     * that points at it.
     *
     * @return the horizontal and the vertical position
     */
    public double[] savePoint() {
        return new double[] {SAVE_X, Heading.PLAQUE_LINE};
    }

    @Override
    protected void paintScreen(Canvas canvas) {
        Heading.paint(canvas, TITLE, STRAPLINE);
        canvas.text(STYLE_LABEL, Type.LABEL, Palette.alpha(Palette.GOLD, LABEL_ALPHA), Heading.INDENT,
                STYLE_LABEL_BASELINE, Canvas.LEFT);
        paintAggression(canvas);
        paintStatus(canvas);
        canvas.diamond((SAVE_X + BACK_X) / 2.0, Heading.PLAQUE_LINE, SEPARATOR_RADIUS,
                Palette.alpha(Palette.GOLD, SEPARATOR_ALPHA));
        paintMessage(canvas);
        KeyHints.paint(canvas, Heading.HINTS_LEFT, Heading.HINTS_BASELINE, 1.0,
                providerModel == null ? PROFILE_HINTS : PROVIDER_HINTS);
    }

    /** The amount, large, with the word for it beside it. */
    private void paintAggression(Canvas canvas) {
        canvas.text(AGGRESSION_LABEL, Type.LABEL, Palette.alpha(Palette.GOLD, LABEL_ALPHA), Heading.INDENT,
                AGGRESSION_LABEL_BASELINE, Canvas.LEFT);
        int percent = this.rail.getValue();
        String percentage = BigDecimal.valueOf(chosenAggression).movePointRight(2).stripTrailingZeros().toPlainString();
        double width = canvas.text(percentage + PERCENT_SIGN, Type.FIGURE_LARGE,
                Palette.alpha(Palette.IVORY, FIGURE_ALPHA), Heading.INDENT, FIGURE_BASELINE, Canvas.LEFT);
        canvas.text(OpponentWording.phraseOf(percent), Type.CAPTION, Palette.alpha(Palette.IVORY, PHRASE_ALPHA),
                Heading.INDENT + width + PHRASE_GAP, FIGURE_BASELINE, Canvas.LEFT);
    }

    /** Who makes the opponent's decisions. */
    private void paintStatus(Canvas canvas) {
        canvas.text(PLAYED_BY_LABEL, Type.LABEL, Palette.alpha(Palette.GOLD, LABEL_ALPHA), Heading.INDENT,
                PLAYED_BY_BASELINE, Canvas.LEFT);
        String status = BUILT_IN;
        if (providerModel != null && !providerModel.getState().selectedProvider().isEmpty()) {
            status = providerModel.getState().selectedProvider()
                    + " when a key is available. The built-in opponent plays if it cannot answer.";
        }
        canvas.text(status, Type.REMARK, Palette.alpha(Palette.IVORY, STATUS_ALPHA), Heading.INDENT,
                STATUS_BASELINE, Canvas.LEFT);
    }

    /** The confirmation of a save, or why a save failed, beside the plaques. */
    private void paintMessage(Canvas canvas) {
        double baseline = Heading.PLAQUE_LINE + MESSAGE_DROP;
        canvas.text("Saved for the next hand.", Type.CAPTION,
                Palette.alpha(Palette.GOLD, MESSAGE_ALPHA * this.savedLight.value()), MESSAGE_RIGHT, baseline,
                Canvas.RIGHT);
        canvas.text(this.errorMessage, Type.REMARK,
                Palette.alpha(Palette.ROSE, MESSAGE_ALPHA * this.errorLight.value()), MESSAGE_RIGHT, baseline,
                Canvas.RIGHT);
    }

    /** Takes over what the use case reported: the saved settings, or why they could not be saved. */
    private void showState(ConfigureState state, boolean saved) {
        if (state.getConfigError() == null || state.getConfigError().isEmpty()) {
            this.loaded = true;
            this.styleNames = new ArrayList<>(availableStyles);
            // Older profiles may name a style that this installation no longer offers.
            if (!this.styleNames.contains(state.getStyleName())) {
                this.styleNames.add(state.getStyleName());
            }
            List<String> labels = new ArrayList<>();
            for (String name : this.styleNames) {
                labels.add(name.toUpperCase(Locale.ROOT));
            }
            this.styles.setItems(labels);
            for (int i = 0; i < this.styleNames.size(); i++) {
                this.styles.setNote(i, OpponentWording.describe(this.styleNames.get(i)));
            }
            this.savedStyle = state.getStyleName();
            this.savedAggression = state.getAggression();
            this.chosenAggression = this.savedAggression;
            this.styles.setChosen(Math.max(0, this.styleNames.indexOf(this.savedStyle)));
            this.rail.setValue((int) Math.round(this.savedAggression * 100));
            this.errorLight.setTarget(0.0);
            showSaved(saved);
        }
        else {
            this.errorMessage = state.getConfigError();
            this.errorLight.setTarget(1.0);
            showSaved(false);
        }
        this.save.setEnabled(hasUnsavedChanges());
        repaint();
    }

    @Override
    public void stateChanged() {
        ConfigureState state = new ConfigureState(viewModel.getState());
        runOnEventThread(() -> showState(state, false));
    }

    @Override
    public void settingsChanged() {
        ConfigureState state = new ConfigureState(viewModel.getState());
        runOnEventThread(() -> showState(state, true));
    }

    private void showSaved(boolean saved) {
        double target = 0.0;
        if (saved) {
            target = 1.0;
        }
        this.savedLight.setTarget(target);
    }

    /** The user changed something: the confirmation and any complaint go, and SAVE wakes up. */
    private void edited() {
        showSaved(false);
        this.errorLight.setTarget(0.0);
        this.save.setEnabled(hasUnsavedChanges());
        repaint();
    }

    private void save() {
        String style = getChosenStyle();
        double aggression = chosenAggression;
        save.setEnabled(false);
        useCases.submit(() -> controller.execute(style, aggression));
    }

    private void openProvider() {
        returningFromProvider = true;
        switchTo(viewManagerModel, ProviderSettingsScreen.VIEW_NAME);
    }

    private void goBack() {
        switchTo(this.viewManagerModel, MainMenuView.VIEW_NAME);
    }
}
