package interface_adapter;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;

/**
 * Base class for view models: holds the state a view displays and notifies
 * the view when that state changes.
 *
 * <p>A presenter gives the view model a new state with {@link #setState} and
 * then calls {@link #firePropertyChanged()}. Every listener is told, on the
 * thread the presenter runs on; a view that must redraw on another thread
 * arranges that itself.
 *
 * @param <T> the type of the state this view model holds
 */
public class ViewModel<T> {

    /** The property name of the event that {@link #firePropertyChanged()} sends. */
    public static final String STATE_PROPERTY = "state";

    private final String viewName;
    private final PropertyChangeSupport support = new PropertyChangeSupport(this);

    // A use case may publish a state on a worker thread while the view reads it on its own thread.
    private volatile T state;

    /**
     * Creates a view model with no state yet.
     *
     * @param viewName the name of the view this view model belongs to
     * @throws IllegalArgumentException if viewName is null or blank
     */
    public ViewModel(String viewName) {
        if (viewName == null || viewName.isBlank()) {
            throw new IllegalArgumentException("viewName must not be blank");
        }
        this.viewName = viewName;
    }

    public String getViewName() {
        return this.viewName;
    }

    /**
     * Returns the current state, or null if none has been set yet.
     */
    public T getState() {
        return this.state;
    }

    /**
     * Replaces the state. Listeners are not told until
     * {@link #firePropertyChanged()} is called.
     *
     * @param state the new state
     */
    public void setState(T state) {
        this.state = state;
    }

    /**
     * Tells every listener that the state has changed. The event has the
     * property name {@link #STATE_PROPERTY} and the current state as its new
     * value; its old value is always null, so listeners are told even when the
     * new state is equal to the one before.
     */
    public void firePropertyChanged() {
        this.support.firePropertyChange(STATE_PROPERTY, null, this.state);
    }

    /**
     * Registers a listener to be told whenever the state changes.
     *
     * @param listener the listener to add
     */
    public void addPropertyChangeListener(PropertyChangeListener listener) {
        this.support.addPropertyChangeListener(listener);
    }

    /**
     * Stops telling a listener about changes of the state.
     *
     * @param listener the listener to remove
     */
    public void removePropertyChangeListener(PropertyChangeListener listener) {
        this.support.removePropertyChangeListener(listener);
    }
}
