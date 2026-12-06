package interface_adapter.configure_bot;

import use_case.configure_bot.ConfigureBotInputBoundary;
import use_case.configure_bot.ConfigureBotInputData;

/**
 * The controller for the Configure Bot Use Case.
 */
public class ConfigureBotController {

    private final ConfigureBotInputBoundary configureBotInteractor;

    public ConfigureBotController(ConfigureBotInputBoundary configureBotInteractor) {
        this.configureBotInteractor = configureBotInteractor;
    }

    /**
     * Reads the stored settings into the view model.
     */
    public void load() {
        configureBotInteractor.load();
    }

    /**
     * Saves the aggression percentage displayed by the settings screen.
     */
    public void savePercent(String styleName, int aggressionPercent) {
        execute(styleName, aggressionPercent / 100.0);
    }

    /**
     * Saves the chosen playing style and aggression.
     *
     * @param styleName  the specified style
     * @param aggression the specified level of aggression
     */
    public void execute(String styleName, double aggression) {
        final ConfigureBotInputData inputData = new ConfigureBotInputData(styleName, aggression);
        configureBotInteractor.execute(inputData);
    }
}
