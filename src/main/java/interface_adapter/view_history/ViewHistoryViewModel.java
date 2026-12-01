package interface_adapter.view_history;

import interface_adapter.ViewModel;

/**
 * The view model of the history screen, where the user looks through the
 * hands that have been played.
 *
 * <p>It starts with the state of a screen for which nothing has been loaded
 * yet, so its state is never null.
 */
public final class ViewHistoryViewModel extends ViewModel<ViewHistoryState> {

    /** The view name of the history screen. */
    public static final String VIEW_NAME = "history";

    /**
     * Creates the view model with the state of a screen for which nothing has
     * been loaded yet.
     */
    public ViewHistoryViewModel() {
        super(VIEW_NAME);
        setState(new ViewHistoryState());
    }
}
