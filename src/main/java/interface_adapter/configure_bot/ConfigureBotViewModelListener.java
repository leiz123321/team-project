package interface_adapter.configure_bot;

/**
 * The view model listener for the Configure Bot Use Case.
 */
public interface ConfigureBotViewModelListener {

    /**
     * The configure state was updated.
     */
    void stateChanged();

    /**
     * A settings change attempt occurred.
     */
    void settingsChanged();
}
