package use_case.configure_bot;

import java.util.List;

/**
 * Applies provider selection and opt-in credential persistence for the opponent settings screen.
 */
public final class ProviderSettingsInteractor implements ProviderSettingsInputBoundary {
    private final ProviderSettingsDataAccessInterface dataAccess;
    private final ProviderSettingsOutputBoundary presenter;
    private final Object credentialUpdates = new Object();

    public ProviderSettingsInteractor(ProviderSettingsDataAccessInterface dataAccess,
                                      ProviderSettingsOutputBoundary presenter) {
        this.dataAccess = dataAccess;
        this.presenter = presenter;
    }

    @Override
    public synchronized void load() {
        final List<String> names;
        final String selected;
        try {
            names = List.copyOf(dataAccess.providerNames());
            selected = dataAccess.selectedProvider();
        } catch (RuntimeException failure) {
            presenter.presentResult("", ProviderSettingsOutcome.SETTINGS_LOAD_FAILED);
            return;
        }
        presenter.presentProviders(names, selected);
    }

    @Override
    public synchronized void selectProvider(String name) {
        final List<String> names;
        try {
            names = List.copyOf(dataAccess.providerNames());
            dataAccess.selectProvider(name);
        } catch (RuntimeException failure) {
            presenter.presentResult(name, ProviderSettingsOutcome.PROVIDER_SELECTION_FAILED);
            return;
        }
        ProviderSettingsOutcome outcome = ProviderSettingsOutcome.PROVIDER_SELECTED;
        try {
            dataAccess.saveSelectedProvider(name);
        } catch (RuntimeException failure) {
            outcome = ProviderSettingsOutcome.PROVIDER_SESSION_ONLY;
        }
        presenter.presentProviders(names, name);
        presenter.presentResult(name, outcome);
    }

    @Override
    public void useKey(String name, char[] key, boolean remember) {
        // Two overlapping save-and-use requests must leave the same last key active and remembered.
        synchronized (credentialUpdates) {
            presenter.presentResult(name, applyKey(name, key, remember));
        }
    }

    private ProviderSettingsOutcome applyKey(String name, char[] key, boolean remember) {
        try {
            if (key == null || key.length == 0 || !dataAccess.setSessionApiKey(name, key)) {
                return ProviderSettingsOutcome.INVALID_KEY;
            }
        } catch (RuntimeException failure) {
            return ProviderSettingsOutcome.SESSION_KEY_SET_FAILED;
        }
        if (!remember) {
            return ProviderSettingsOutcome.SESSION_KEY_SET;
        }
        try {
            dataAccess.rememberApiKey(name, key);
            return ProviderSettingsOutcome.KEY_SAVED;
        } catch (RuntimeException failure) {
            return ProviderSettingsOutcome.SESSION_KEY_SET_SAVE_FAILED;
        }
    }

    @Override
    public void clearSessionKey(String name) {
        changeCredential(name, () -> dataAccess.clearSessionApiKey(name),
                ProviderSettingsOutcome.SESSION_KEY_CLEARED,
                ProviderSettingsOutcome.SESSION_KEY_CLEAR_FAILED);
    }

    @Override
    public void forgetSavedKey(String name) {
        changeCredential(name, () -> dataAccess.forgetApiKey(name),
                ProviderSettingsOutcome.SAVED_KEY_REMOVED,
                ProviderSettingsOutcome.SAVED_KEY_REMOVE_FAILED);
    }

    private void changeCredential(String name, Runnable operation, ProviderSettingsOutcome success,
                                  ProviderSettingsOutcome failure) {
        synchronized (credentialUpdates) {
            try {
                operation.run();
            } catch (RuntimeException exception) {
                presenter.presentResult(name, failure);
                return;
            }
            presenter.presentResult(name, success);
        }
    }
}
