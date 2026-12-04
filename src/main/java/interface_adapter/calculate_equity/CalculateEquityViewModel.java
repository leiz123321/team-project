package interface_adapter.calculate_equity;

import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The view model of the chance-of-winning screen. The presenter publishes a
 * new state to it, and the screen listens to it.
 *
 * <p>It starts with {@link CalculateEquityState#empty()}, so its state is
 * never null.
 */
public final class CalculateEquityViewModel {

    /**
     * The view name of the chance-of-winning screen.
     */
    public static final String VIEW_NAME = "equity";

    /**
     * The name of the property that changes when a new state is published.
     */
    public static final String STATE_PROPERTY = "state";

    /**
     * The 52 cards the user can choose from, as text, highest rank first and
     * in the suit order ♠ ♥ ♦ ♣ within a rank: "A♠", "A♥", ..., "2♣".
     */
    public static final List<String> CARD_CHOICES = allCards();

    private static final String RANKS_HIGH_FIRST = "A K Q J 10 9 8 7 6 5 4 3 2";
    private static final String SUITS = "♠♥♦♣";

    private final PropertyChangeSupport changes = new PropertyChangeSupport(this);
    private volatile CalculateEquityState state = CalculateEquityState.empty();

    private static List<String> allCards() {
        List<String> cards = new ArrayList<>();
        for (String rank : RANKS_HIGH_FIRST.split(" ")) {
            for (char suit : SUITS.toCharArray()) {
                cards.add(rank + suit);
            }
        }
        return Collections.unmodifiableList(cards);
    }

    /**
     * Returns the name used to display the screen.
     */
    public String getViewName() {
        return VIEW_NAME;
    }

    public CalculateEquityState getState() {
        return this.state;
    }

    public void setState(CalculateEquityState state) {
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
