package app;

import java.util.Objects;
import java.util.function.Function;

import interface_adapter.ViewManagerModel;
import interface_adapter.calculate_equity.CalculateEquityController;
import interface_adapter.calculate_equity.CalculateEquityPresenter;
import interface_adapter.calculate_equity.CalculateEquityViewModel;
import interface_adapter.view_history.ViewHistoryController;
import interface_adapter.view_history.ViewHistoryPresenter;
import interface_adapter.view_history.ViewHistoryViewModel;
import use_case.calculate_equity.CalculateEquityInputBoundary;
import use_case.calculate_equity.CalculateEquityOutputBoundary;
import use_case.view_history.ViewHistoryInputBoundary;
import use_case.view_history.ViewHistoryOutputBoundary;
import view.EquityView;
import view.HistoryView;
import view.UseCaseQueue;
import view.ViewManager;

/** Wires each optional screen when its team supplies the corresponding use case. */
public final class OptionalScreens {
    private Function<ViewHistoryOutputBoundary, ViewHistoryInputBoundary> history;
    private Function<CalculateEquityOutputBoundary, CalculateEquityInputBoundary> equity;

    /** The factory receives the history presenter and returns the use case that handles requests. */
    public OptionalScreens withHistory(Function<ViewHistoryOutputBoundary, ViewHistoryInputBoundary> factory) {
        history = Objects.requireNonNull(factory);
        return this;
    }

    /** The factory receives the odds presenter and returns the use case that handles requests. */
    public OptionalScreens withEquity(Function<CalculateEquityOutputBoundary, CalculateEquityInputBoundary> factory) {
        equity = Objects.requireNonNull(factory);
        return this;
    }

    void register(ViewManager screens, ViewManagerModel navigation, UseCaseQueue queue) {
        if (history != null) {
            ViewHistoryViewModel model = new ViewHistoryViewModel();
            ViewHistoryController controller = new ViewHistoryController(history.apply(new ViewHistoryPresenter(model)));
            screens.addScreen("History", new HistoryView(navigation, model, controller, queue));
        }
        if (equity != null) {
            CalculateEquityViewModel model = new CalculateEquityViewModel();
            CalculateEquityController controller = new CalculateEquityController(
                    equity.apply(new CalculateEquityPresenter(model)));
            screens.addScreen("Odds", new EquityView(navigation, model, controller, queue));
        }
    }
}
