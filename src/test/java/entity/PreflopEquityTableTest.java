package entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class PreflopEquityTableTest {
    private static final double EXACT = 1e-12;
    private static final double ALL_HOLE_CARDS = 1326.0;

    private final PreflopEquityTable table = new PreflopEquityTable();

    @Test
    void looksUpTheChancesOfAPairOfAces() {
        EquityResult aces = this.table.lookup(Cards.card("A♠"), Cards.card("A♥"));

        assertEquals(0.8492, aces.getWin(), EXACT);
        assertEquals(0.0055, aces.getTie(), EXACT);
        assertEquals(1.0 - 0.8492 - 0.0055, aces.getLose(), EXACT);
    }

    @Test
    void theOrderOfTheTwoCardsDoesNotMatter() {
        Card ace = Cards.card("A♠");
        Card king = Cards.card("K♥");

        assertEquals(this.table.lookup(ace, king).getWin(), this.table.lookup(king, ace).getWin(), EXACT);
        assertEquals(this.table.rank(ace, king), this.table.rank(king, ace));
        assertEquals(this.table.shareOfWeakerHands(ace, king), this.table.shareOfWeakerHands(king, ace), EXACT);
    }

    @Test
    void cardsOfOneSuitAreWorthMoreThanTheSameRanksInTwoSuits() {
        double suited = this.table.lookup(Cards.card("A♠"), Cards.card("K♠")).getWin();
        double offsuit = this.table.lookup(Cards.card("A♠"), Cards.card("K♥")).getWin();

        assertEquals(0.6623, suited, EXACT);
        assertEquals(0.6450, offsuit, EXACT);
    }

    @Test
    void ranksTheBigPairsFirst() {
        assertEquals(1, this.table.rank(Cards.card("A♠"), Cards.card("A♥")));
        assertEquals(2, this.table.rank(Cards.card("K♠"), Cards.card("K♥")));
        assertEquals(3, this.table.rank(Cards.card("Q♠"), Cards.card("Q♥")));
    }

    @Test
    void ranksAceKingOfOneSuitJustBelowTheEights() {
        // Against a random hand, 8-8 expects 69.2% of the pot, A-K suited 67.1%, and 7-7 66.2%.
        assertEquals(8, this.table.rank(Cards.card("A♠"), Cards.card("K♠")));
        assertTrue(this.table.rank(Cards.card("A♠"), Cards.card("K♥")) > 8);
    }

    @Test
    void ranksThreeTwoOfDifferentSuitsLast() {
        assertEquals(PreflopEquityTable.KINDS, this.table.rank(Cards.card("3♠"), Cards.card("2♥")));
        assertEquals(0.0, this.table.shareOfWeakerHands(Cards.card("3♠"), Cards.card("2♥")), EXACT);
    }

    @Test
    void countsEachKindOfHandAsOftenAsItCanBeDealt() {
        // Only the six ways to be dealt two aces are not weaker than two aces.
        assertEquals((ALL_HOLE_CARDS - 6) / ALL_HOLE_CARDS,
                this.table.shareOfWeakerHands(Cards.card("A♠"), Cards.card("A♥")), EXACT);
        // Two kings are beaten only by the six ways to hold two aces.
        assertEquals((ALL_HOLE_CARDS - 12) / ALL_HOLE_CARDS,
                this.table.shareOfWeakerHands(Cards.card("K♠"), Cards.card("K♥")), EXACT);
    }

    @Test
    void givesEveryKindOfStartingHandARankFrom1To169() {
        Set<Integer> ranks = new HashSet<>();
        Rank[] all = Rank.values();
        for (Rank high : all) {
            for (Rank low : all) {
                if (low.compareTo(high) > 0) {
                    continue;
                }
                ranks.add(this.table.rank(new Card(high, Suit.SPADE), new Card(low, Suit.HEART)));
                if (low != high) {
                    ranks.add(this.table.rank(new Card(high, Suit.SPADE), new Card(low, Suit.SPADE)));
                }
            }
        }
        assertTrue(ranks.contains(1));
        assertTrue(ranks.contains(PreflopEquityTable.KINDS));
        for (int rank : ranks) {
            assertTrue(rank >= 1 && rank <= PreflopEquityTable.KINDS, "rank " + rank);
        }
    }

    @Test
    void needsTwoDifferentCards() {
        Card ace = Cards.card("A♠");

        assertThrows(IllegalArgumentException.class, () -> this.table.lookup(null, ace));
        assertThrows(IllegalArgumentException.class, () -> this.table.lookup(ace, null));
        assertThrows(IllegalArgumentException.class, () -> this.table.lookup(ace, Cards.card("A♠")));
        assertThrows(IllegalArgumentException.class, () -> this.table.rank(ace, ace));
        assertThrows(IllegalArgumentException.class, () -> this.table.shareOfWeakerHands(ace, null));
    }
}
