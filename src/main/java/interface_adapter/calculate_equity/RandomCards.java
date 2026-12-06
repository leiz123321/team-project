package interface_adapter.calculate_equity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;

/**
 * Picks random cards for the chance-of-winning screen's "Random" buttons,
 * from the cards on offer in {@link CalculateEquityViewModel#CARD_CHOICES},
 * leaving out cards that are already in use elsewhere on the screen.
 */
public class RandomCards {
    private final Random random;

    /**
     * Creates the picker.
     *
     * @param random the source of randomness; pass a seeded one in tests
     * @throws IllegalArgumentException if random is null
     */
    public RandomCards(Random random) {
        if (random == null) {
            throw new IllegalArgumentException("random must not be null");
        }
        this.random = random;
    }

    /**
     * Picks different cards, none of them already taken.
     *
     * @param count how many cards to pick
     * @param taken the cards already in use, as text; texts that are not
     *              cards, such as empty slots, are ignored
     * @return a new list of the picked cards, as text
     * @throws IllegalArgumentException if count is negative or there are not
     *                                  enough cards left to pick from
     */
    public List<String> pick(int count, Collection<String> taken) {
        List<String> left = new ArrayList<>(CalculateEquityViewModel.CARD_CHOICES);
        left.removeAll(taken);
        if (count < 0 || count > left.size()) {
            throw new IllegalArgumentException("cannot pick " + count + " of "
                    + left.size() + " cards");
        }
        List<String> picked = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            picked.add(left.remove(this.random.nextInt(left.size())));
        }
        return picked;
    }
}
