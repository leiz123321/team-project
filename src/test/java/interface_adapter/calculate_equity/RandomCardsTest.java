package interface_adapter.calculate_equity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

class RandomCardsTest {

    @Test
    void needsASourceOfRandomness() {
        assertThrows(IllegalArgumentException.class, () -> new RandomCards(null));
    }

    @Test
    void picksDifferentCardsThatAreOnOfferAndNotTaken() {
        RandomCards picker = new RandomCards(new Random(7));
        List<String> taken = List.of("A♠", "K♠", "", "Q♠");

        for (int round = 0; round < 200; round++) {
            List<String> picked = picker.pick(5, taken);

            assertEquals(5, picked.size());
            assertEquals(5, new HashSet<>(picked).size());
            assertTrue(CalculateEquityViewModel.CARD_CHOICES.containsAll(picked));
            for (String card : picked) {
                assertFalse(taken.contains(card), card + " was taken");
            }
        }
    }

    @Test
    void picksTheSameCardsFromTheSameSeed() {
        assertEquals(new RandomCards(new Random(42)).pick(3, List.of()),
                new RandomCards(new Random(42)).pick(3, List.of()));
    }

    @Test
    void canPickEveryCardThatIsLeft() {
        List<String> taken = new ArrayList<>(CalculateEquityViewModel.CARD_CHOICES.subList(0, 50));

        List<String> picked = new RandomCards(new Random(1)).pick(2, taken);

        assertEquals(new HashSet<>(CalculateEquityViewModel.CARD_CHOICES.subList(50, 52)), new HashSet<>(picked));
        assertEquals(List.of(), new RandomCards(new Random(1)).pick(0, taken));
    }

    @Test
    void cannotPickMoreCardsThanAreLeftOrANegativeNumber() {
        RandomCards picker = new RandomCards(new Random(1));
        List<String> taken = CalculateEquityViewModel.CARD_CHOICES.subList(0, 50);

        assertThrows(IllegalArgumentException.class, () -> picker.pick(3, taken));
        assertThrows(IllegalArgumentException.class, () -> picker.pick(-1, List.of()));
    }
}
