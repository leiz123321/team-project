package interface_adapter.calculate_equity;

import java.util.ArrayList;
import java.util.List;

import use_case.calculate_equity.CalculateEquityInputBoundary;
import use_case.calculate_equity.CalculateEquityInputData;

/**
 * Passes the cards the user entered on the chance-of-winning screen to the
 * use case "Calculate the chance of winning".
 */
public class CalculateEquityController {
    private final CalculateEquityInputBoundary interactor;

    /**
     * Creates the controller.
     *
     * @param interactor the use case to run
     * @throws IllegalArgumentException if interactor is null
     */
    public CalculateEquityController(CalculateEquityInputBoundary interactor) {
        if (interactor == null) {
            throw new IllegalArgumentException("interactor must not be null");
        }
        this.interactor = interactor;
    }

    /**
     * Asks for the chances of the given cards. Slots the user left empty
     * (null or blank texts) are left out, and spaces around a card are
     * removed. The result arrives through the chance-of-winning view model.
     *
     * @param holeCards     the texts of the user's hole-card slots
     * @param boardCards    the texts of the community-card slots
     * @param opponentCards the texts of the opponent's hole-card slots; left
     *                      empty, the opponent may hold any two unseen cards
     */
    public void execute(List<String> holeCards, List<String> boardCards,
                        List<String> opponentCards) {
        this.interactor.execute(new CalculateEquityInputData(filled(holeCards), filled(boardCards),
                filled(opponentCards)));
    }

    private static List<String> filled(List<String> slots) {
        List<String> cards = new ArrayList<>();
        if (slots != null) {
            for (String slot : slots) {
                if (slot != null && !slot.isBlank()) {
                    cards.add(slot.trim());
                }
            }
        }
        return cards;
    }
}
