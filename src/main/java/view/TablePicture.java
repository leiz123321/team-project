package view;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import interface_adapter.table.CardIds;
import interface_adapter.table.TableState;
import view.stage.FrameState;
import view.stage.Stage;
import view.stage.Stage.Slot;
import view.stage.Stage.Spot;
import view.stage.StagePack;

/**
 * What lies on the table when nothing is moving: the card in each slot and
 * whether it is face up, the chips at each spot, and where the dealer button
 * is. There are two ways to get one: from a {@link TableState}, which gives
 * the picture that state calls for, and from a {@link Stage}, which gives the
 * picture the stage shows. The two are equal when the screen tells the truth.
 *
 * <p>This is the one place that knows how a state of the game lies on the
 * felt:
 * <ul>
 *   <li>the human's cards lie face up in the two near slots, the opponent's
 *       in the two far slots, face down until a showdown, and the community
 *       cards in the middle row from the left;</li>
 *   <li>a hand that ended with a fold leaves no cards on the table: they
 *       have all gone back to the deck. (The stage can only collect the
 *       cards all at once. When it can take back one player's cards, a fold
 *       should leave the winner's cards and the community cards where they
 *       are, and this rule and {@link TableDirector} change together.)</li>
 *   <li>the chips of each stack, of each bet, and of the pot stand at their
 *       spots, and the button lies at the dealer's side once a hand has been
 *       dealt.</li>
 * </ul>
 */
final class TablePicture {

    /** The slots of the human's two cards. */
    static final List<Slot> HUMAN_SLOTS = List.of(Slot.PLAYER_1, Slot.PLAYER_2);

    /** The slots of the opponent's two cards. */
    static final List<Slot> OPPONENT_SLOTS = List.of(Slot.OPPONENT_1, Slot.OPPONENT_2);

    /** The slots of the community cards, in the order the cards are revealed. */
    static final List<Slot> COMMUNITY_SLOTS = List.of(Slot.COMMUNITY_1, Slot.COMMUNITY_2, Slot.COMMUNITY_3,
            Slot.COMMUNITY_4, Slot.COMMUNITY_5);

    /** The dealer of a table at which no hand has been dealt: the button is not on the table. */
    static final int NO_DEALER = FrameState.DEALER_NONE;

    /** The human as the dealer. */
    static final int HUMAN_DEALER = FrameState.DEALER_HUMAN;

    /** The opponent as the dealer. */
    static final int OPPONENT_DEALER = FrameState.DEALER_OPPONENT;

    private static final int UNKNOWN = -1;
    private static final String UP = " up";
    private static final String DOWN = " down";

    private final String[] cards;
    private final boolean[] faceUp;
    private final int[] amounts;
    private final int[][] columns;
    private final int dealer;

    private TablePicture(String[] cards, boolean[] faceUp, int[] amounts, int[][] columns, int dealer) {
        this.cards = cards;
        this.faceUp = faceUp;
        this.amounts = amounts;
        this.columns = columns;
        this.dealer = dealer;
    }

    /**
     * Returns the picture a state of the table calls for.
     *
     * @param state the state
     * @param pack the asset pack of the stage, which knows how an amount of
     *        chips is stacked
     * @return the picture
     */
    static TablePicture of(TableState state, StagePack pack) {
        String[] cards = new String[Slot.values().length];
        boolean[] faceUp = new boolean[cards.length];
        if (!state.getHumanCards().isEmpty() && !endedWithAFold(state)) {
            place(cards, faceUp, HUMAN_SLOTS, state.getHumanCards());
            place(cards, faceUp, OPPONENT_SLOTS, state.getOpponentCards());
            place(cards, faceUp, COMMUNITY_SLOTS, state.getBoardCards());
        }
        int[] amounts = new int[Spot.values().length];
        amounts[Spot.PLAYER_STACK.ordinal()] = state.getHumanChips();
        amounts[Spot.OPPONENT_STACK.ordinal()] = state.getOpponentChips();
        amounts[Spot.POT.ordinal()] = state.getPot();
        amounts[Spot.PLAYER_BET.ordinal()] = state.getHumanBet();
        amounts[Spot.OPPONENT_BET.ordinal()] = state.getOpponentBet();
        int[][] columns = new int[amounts.length][pack.columnCount()];
        for (int spot = 0; spot < amounts.length; spot++) {
            pack.breakdown(amounts[spot], columns[spot]);
        }
        int dealer = NO_DEALER;
        if (state.getHandNumber() > 0 && state.isHumanDealer()) {
            dealer = HUMAN_DEALER;
        }
        else if (state.getHandNumber() > 0) {
            dealer = OPPONENT_DEALER;
        }
        return new TablePicture(cards, faceUp, amounts, columns, dealer);
    }

    /**
     * Returns the picture a stage shows, or will show when what is moving on
     * it has come to rest.
     *
     * @param stage the stage
     * @return the picture; the amounts of its chips are not known, only how
     *         they are stacked
     */
    static TablePicture shownOn(Stage stage) {
        StagePack pack = stage.pack();
        FrameState frame = new FrameState(pack);
        stage.capture(frame);
        String[] cards = new String[Slot.values().length];
        boolean[] faceUp = new boolean[cards.length];
        for (int slot = 0; slot < cards.length; slot++) {
            cards[slot] = frame.card(slot);
            faceUp[slot] = cards[slot] != null && frame.isFaceUp(slot);
        }
        int[] amounts = new int[Spot.values().length];
        Arrays.fill(amounts, UNKNOWN);
        int[][] columns = new int[amounts.length][pack.columnCount()];
        for (int spot = 0; spot < amounts.length; spot++) {
            for (int column = 0; column < columns[spot].length; column++) {
                columns[spot][column] = frame.column(spot, column);
            }
        }
        return new TablePicture(cards, faceUp, amounts, columns, frame.dealer());
    }

    /**
     * Returns whether a state is that of a hand one player gave up: the hand
     * is over and the opponent's cards were never shown.
     *
     * @param state the state
     * @return true if the hand ended with a fold
     */
    static boolean endedWithAFold(TableState state) {
        return state.isHandOver() && state.getOpponentCards().contains(CardIds.BACK);
    }

    /**
     * Returns the card in a slot.
     *
     * @param slot the slot
     * @return the id of the card, {@link CardIds#BACK} for a card whose face
     *         is not known, or null if the slot is empty
     */
    String card(Slot slot) {
        return this.cards[slot.ordinal()];
    }

    /**
     * Returns whether the card in a slot lies face up.
     *
     * @param slot the slot
     * @return true if there is a card and it lies face up
     */
    boolean isFaceUp(Slot slot) {
        return this.faceUp[slot.ordinal()];
    }

    /**
     * Returns the chips at a spot.
     *
     * @param spot the spot
     * @return the amount, or -1 for a picture taken from a stage
     */
    int chips(Spot spot) {
        return this.amounts[spot.ordinal()];
    }

    /**
     * Returns where the dealer button lies: {@link #HUMAN_DEALER},
     * {@link #OPPONENT_DEALER}, or {@link #NO_DEALER}.
     */
    int dealer() {
        return this.dealer;
    }

    /**
     * Returns whether any slot holds a card.
     */
    boolean hasCards() {
        boolean any = false;
        for (String card : this.cards) {
            any = any || card != null;
        }
        return any;
    }

    /**
     * Returns whether another picture has the same cards, the same way up,
     * in the same slots.
     *
     * @param other the other picture
     * @return true if the cards are the same
     */
    boolean sameCardsAs(TablePicture other) {
        return Arrays.equals(this.cards, other.cards) && Arrays.equals(this.faceUp, other.faceUp);
    }

    @Override
    public boolean equals(Object other) {
        boolean same = false;
        if (other instanceof TablePicture) {
            TablePicture picture = (TablePicture) other;
            same = sameCardsAs(picture) && Arrays.deepEquals(this.columns, picture.columns)
                    && this.dealer == picture.dealer;
        }
        return same;
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(this.cards) + Arrays.hashCode(this.faceUp) + Arrays.deepHashCode(this.columns)
                + this.dealer;
    }

    /**
     * Returns the picture in words, for the message of a failed check.
     */
    @Override
    public String toString() {
        List<String> parts = new ArrayList<>();
        for (Slot slot : Slot.values()) {
            String card = this.cards[slot.ordinal()];
            if (card != null && this.faceUp[slot.ordinal()]) {
                parts.add(slot + " " + card + UP);
            }
            else if (card != null) {
                parts.add(slot + " " + card + DOWN);
            }
        }
        for (Spot spot : Spot.values()) {
            parts.add(spot + " " + Arrays.toString(this.columns[spot.ordinal()]));
        }
        parts.add("dealer " + this.dealer);
        return String.join(", ", parts);
    }

    private static void place(String[] cards, boolean[] faceUp, List<Slot> slots, List<String> ids) {
        for (int i = 0; i < ids.size() && i < slots.size(); i++) {
            int slot = slots.get(i).ordinal();
            cards[slot] = ids.get(i);
            faceUp[slot] = !CardIds.BACK.equals(ids.get(i));
        }
    }
}
