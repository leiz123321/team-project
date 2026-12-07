package use_case.configure_bot;

import entity.BotProfile;

/**
 * The interactor for the Configure Bot Use Case.
 */
public class ConfigureBotInteractor implements ConfigureBotInputBoundary {
    private final ConfigureBotDataAccessInterface dataAccessObject;
    private final ConfigureBotOutputBoundary presenter;

    public ConfigureBotInteractor(ConfigureBotDataAccessInterface dataAccessObject,
                                  ConfigureBotOutputBoundary presenter) {
        this.dataAccessObject = dataAccessObject;
        this.presenter = presenter;
    }

    @Override
    public void load() {
        final BotProfile profile;
        try {
            profile = dataAccessObject.load();
        } catch (RuntimeException exception) {
            presenter.prepareLoadFailView("The opponent settings could not be loaded.");
            return;
        }
        presenter.prepareLoadedView(new ConfigureBotOutputData(profile.getStyleName(),
                profile.getAggression()));
    }

    @Override
    public void execute(ConfigureBotInputData inputData) {
        if (inputData.getStyleName() == null || inputData.getStyleName().isBlank()) {
            presenter.prepareFailView("styleName cannot be empty");
        } else if (Double.isNaN(inputData.getAggression())
                || inputData.getAggression() < 0.0
                || inputData.getAggression() > 1.0) {
            presenter.prepareFailView("aggression must be between 0 and 1");
        } else {
            final BotProfile profile = new BotProfile(inputData.getStyleName(),
                    inputData.getAggression());

            try {
                dataAccessObject.save(profile);
            } catch (RuntimeException exception) {
                presenter.prepareFailView("The opponent settings could not be saved.");
                return;
            }

            final ConfigureBotOutputData outputData =
                    new ConfigureBotOutputData(inputData.getStyleName(),
                            inputData.getAggression());

            presenter.prepareSuccessView(outputData);
        }
    }
}
