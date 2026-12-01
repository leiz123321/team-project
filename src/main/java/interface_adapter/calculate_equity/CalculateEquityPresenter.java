package interface_adapter.calculate_equity;

import java.util.List;
import java.util.Locale;

import use_case.calculate_equity.CalculateEquityOutputBoundary;
import use_case.calculate_equity.CalculateEquityOutputData;

/**
 * Shows the result of the use case "Calculate the chance of winning" on the
 * chance-of-winning screen, by publishing a new state to its view model.
 */
public class CalculateEquityPresenter implements CalculateEquityOutputBoundary {
    private static final String EXACT =
            "Exact: every way the remaining cards can fall was counted, against every hand the opponent could hold.";
    private static final String FROM_TABLE =
            "Before the flop the chances are read from a table worked out in advance, "
                    + "accurate to about 0.03 percentage points.";
    private static final String NO_BOARD = "no community cards";
    private static final String SEPARATOR = "  |  ";

    private final CalculateEquityViewModel viewModel;

    /**
     * Creates the presenter.
     *
     * @param viewModel the view model of the chance-of-winning screen
     * @throws IllegalArgumentException if viewModel is null
     */
    public CalculateEquityPresenter(CalculateEquityViewModel viewModel) {
        if (viewModel == null) {
            throw new IllegalArgumentException("viewModel must not be null");
        }
        this.viewModel = viewModel;
    }

    @Override
    public void prepareSuccessView(CalculateEquityOutputData outputData) {
        String board = NO_BOARD;
        if (!outputData.getBoardCards().isEmpty()) {
            board = String.join(" ", outputData.getBoardCards());
        }
        String method = FROM_TABLE;
        if (outputData.isExact()) {
            method = EXACT;
        }
        CalculateEquityState state = new CalculateEquityState.Builder()
                .setChances(outputData.getWin(), percent(outputData.getWin()),
                        outputData.getTie(), percent(outputData.getTie()),
                        outputData.getLose(), percent(outputData.getLose()))
                .setCards(String.join(" ", outputData.getHoleCards()) + SEPARATOR + board)
                .setSituation(situationOf(outputData.getStreet()))
                .setEquityText(percent(outputData.getEquity()))
                .setMethod(method)
                .build();
        publish(state);
    }

    /**
     * Shows why the cards could not be used. Any chances shown before are
     * taken away, because they belong to cards the user has since changed.
     *
     * @param errorMessage the reason, as a sentence for the user
     */
    @Override
    public void prepareFailView(String errorMessage) {
        publish(new CalculateEquityState.Builder().setErrorMessage(errorMessage).build());
    }

    private static String percent(double chance) {
        return String.format(Locale.ROOT, "%.1f%%", chance * 100);
    }

    private static String situationOf(String street) {
        List<String> streets = List.of("PREFLOP", "FLOP", "TURN", "RIVER");
        List<String> words = List.of("Before the flop", "On the flop", "On the turn", "On the river");
        int index = streets.indexOf(street);
        if (index < 0) {
            return "";
        }
        return words.get(index);
    }

    private void publish(CalculateEquityState state) {
        this.viewModel.setState(state);
        this.viewModel.firePropertyChanged();
    }
}
