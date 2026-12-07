package interface_adapter.configure_bot;

import use_case.configure_bot.ConfigureBotOutputBoundary;
import use_case.configure_bot.ConfigureBotOutputData;

/**
 * The presenter for the Configure Bot Use Case.
 */
public class ConfigureBotPresenter implements ConfigureBotOutputBoundary {

    private final ConfigureBotViewModel configureBotViewModel;

    public ConfigureBotPresenter(ConfigureBotViewModel configureBotViewModel) {
        this.configureBotViewModel = configureBotViewModel;
    }

    @Override
    public void prepareLoadedView(ConfigureBotOutputData outputData) {
        updateProfile(outputData);
        configureBotViewModel.notifyStateChanged();
    }

    @Override
    public void prepareLoadFailView(String errorMessage) {
        configureBotViewModel.getState().setConfigError(errorMessage);
        configureBotViewModel.notifyStateChanged();
    }

    @Override
    public void prepareSuccessView(ConfigureBotOutputData outputData) {
        updateProfile(outputData);
        configureBotViewModel.notifySettingsChangeUpdate();
    }

    private void updateProfile(ConfigureBotOutputData outputData) {
        configureBotViewModel.getState().setStyleName(outputData.getStyleName());
        configureBotViewModel.getState().setAggression(outputData.getAggression());
        configureBotViewModel.getState().setConfigError("");
    }

    @Override
    public void prepareFailView(String errorMessage) {
        configureBotViewModel.getState().setConfigError(errorMessage);
        configureBotViewModel.notifySettingsChangeUpdate();
    }
}
