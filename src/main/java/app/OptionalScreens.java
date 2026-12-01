package app;

import java.util.Objects;
import java.util.function.Function;

import javax.swing.JComponent;

import interface_adapter.ViewManagerModel;
import interface_adapter.calculate_equity.CalculateEquityController;
import interface_adapter.calculate_equity.CalculateEquityPresenter;
import interface_adapter.calculate_equity.CalculateEquityViewModel;
import use_case.calculate_equity.CalculateEquityInputBoundary;
import use_case.calculate_equity.CalculateEquityOutputBoundary;
import view.EquityView;
import view.UseCaseQueue;
import view.ViewManager;

/** Adds optional team features to the main menu when supplied. */
public final class OptionalScreens {
    private JComponent historyPage;
    private Function<CalculateEquityOutputBoundary, CalculateEquityInputBoundary> equity;

    /** Registers the history page assembled by the team member responsible for UC4. */
    public OptionalScreens withHistory(JComponent page) {
        historyPage = Objects.requireNonNull(page);
        return this;
    }

    /** The factory receives the odds presenter and returns the use case that handles requests. */
    public OptionalScreens withEquity(Function<CalculateEquityOutputBoundary, CalculateEquityInputBoundary> factory) {
        equity = Objects.requireNonNull(factory);
        return this;
    }

    void register(ViewManager screens, ViewManagerModel navigation, UseCaseQueue queue) {
        if (historyPage != null) {
            screens.addScreen("History", historyPage);
        }
        if (equity != null) {
            CalculateEquityViewModel model = new CalculateEquityViewModel();
            CalculateEquityController controller = new CalculateEquityController(
                    equity.apply(new CalculateEquityPresenter(model)));
            screens.addScreen("Odds", new EquityView(navigation, model, controller, queue));
        }
    }
}
