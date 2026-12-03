package interface_adapter.view_history;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;

/**
 * The view model of the hand history screen. The presenter publishes a new
 * state to it, and the screen listens to it.
 *
 * <p>It starts with {@link ViewHistoryState#empty()}, so its state is never
 * null.
 */
public final class ViewHistoryViewModel {

    /** The view name of the hand history screen. */
    public static final String VIEW_NAME = "history";

    /** The name of the property that changes when a new state is published. */
    public static final String STATE_PROPERTY = "state";

    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private volatile ViewHistoryState state = ViewHistoryState.empty();

    public String getViewName() {
        return VIEW_NAME;
    }

    public ViewHistoryState getState() {
        return this.state;
    }

    public void setState(ViewHistoryState state) {
        this.state = state;
    }

    /**
     * Tells every listener that the state has changed, even if the new state
     * looks the same as the old one.
     */
    public void firePropertyChanged() {
        this.changes.firePropertyChange(STATE_PROPERTY, null, this.state);
    }

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        this.changes.addPropertyChangeListener(listener);
    }

    public void removePropertyChangeListener(PropertyChangeListener listener) {
        this.changes.removePropertyChangeListener(listener);
    }
}
