package interface_adapter.configure_bot;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.List;

/**
 * Publishes immutable display state to the settings screen, including
 * results from background operations.
 */
public final class ProviderSettingsViewModel {
    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private volatile State state = new State(List.of(), "", "");

    public State getState() {
        return state;
    }

    public void addPropertyChangeListener(PropertyChangeListener listener) {
        changes.addPropertyChangeListener(listener);
    }

    synchronized void showProviders(List<String> names, String selected, String message) {
        publish(new State(List.copyOf(names), selected, message));
    }

    synchronized void showMessage(String provider, String message) {
        if (provider == null || provider.isEmpty() || provider.equals(state.selectedProvider())) {
            publish(new State(state.providerNames(), state.selectedProvider(), message));
        }
    }

    private void publish(State updated) {
        State previous = state;
        state = updated;
        changes.firePropertyChange("state", previous, updated);
    }

    /**
     * Only information that can be displayed; credentials never enter the view model.
     */
    public static final class State {
        private final List<String> names;
        private final String selected;
        private final String message;

        private State(List<String> names, String selected, String message) {
            this.names = names;
            this.selected = selected;
            this.message = message;
        }

        public List<String> providerNames() {
            return names;
        }

        public String selectedProvider() {
            return selected;
        }

        public String message() {
            return message;
        }
    }
}
