package interface_adapter;

/**
 * Keeps track of which screen is currently showing. Its state is the name of
 * the active view, which is the view name of that view's own view model; it
 * is empty until a view has been chosen.
 *
 * <p>To switch screens, set the state to the name of the view to show and call
 * {@link #firePropertyChanged()}.
 */
public final class ViewManagerModel extends ViewModel<String> {

    /** The view name of this view model. */
    public static final String VIEW_NAME = "view manager";

    private static final String NO_VIEW = "";

    /**
     * Creates the model with no active view.
     */
    public ViewManagerModel() {
        super(VIEW_NAME);
        setState(NO_VIEW);
    }
}
