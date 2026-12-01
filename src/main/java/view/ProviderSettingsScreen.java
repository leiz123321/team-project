package view;

import java.awt.event.KeyEvent;

import interface_adapter.ViewManagerModel;
import interface_adapter.configure_bot.ConfigureBotViewModel;
import interface_adapter.configure_bot.ProviderSettingsController;
import interface_adapter.configure_bot.ProviderSettingsViewModel;
import view.ui.Backdrop;
import view.ui.Canvas;
import view.ui.Heading;
import view.ui.KeyHints;
import view.ui.Plaque;
import view.ui.Screen;
import view.ui.Viewport;

/** The language model provider and masked key entry for the opponent. */
public final class ProviderSettingsScreen extends Screen {
    public static final String VIEW_NAME = "provider settings";

    private final OpponentKeyPanel keys;

    public ProviderSettingsScreen(ViewManagerModel navigation, ProviderSettingsController controller,
                                  ProviderSettingsViewModel model) {
        super(VIEW_NAME, Backdrop.QUIET);
        keys = new OpponentKeyPanel(controller, model);
        add(keys);
        Plaque back = addControl(new Plaque(animator(), "BACK", "esc", 1728.0, Heading.PLAQUE_LINE,
                Plaque.STANDARD_WIDTH, () -> switchTo(navigation, ConfigureBotViewModel.VIEW_NAME)));
        bindKey(KeyEvent.VK_ESCAPE, 0, back::activate);
    }

    @Override
    public void doLayout() {
        Viewport viewport = new Viewport(getWidth(), getHeight());
        double scale = viewport.getScale();
        int x = (int) Math.round((Heading.INDENT - viewport.toDesignX(0)) * scale);
        int y = (int) Math.round((314.0 - viewport.toDesignY(0)) * scale);
        keys.fitToScale(scale);
        keys.setBounds(x, y, (int) Math.round(1120 * scale), keys.getPreferredSize().height);
    }

    @Override
    public void onHide() {
        super.onHide();
        keys.clearDraft();
    }

    @Override
    protected void paintScreen(Canvas canvas) {
        Heading.paint(canvas, "PROVIDER", "Choose the language model for your opponent.");
        KeyHints.paint(canvas, Heading.HINTS_LEFT, Heading.HINTS_BASELINE, 1.0, "TAB", "next field");
    }
}
