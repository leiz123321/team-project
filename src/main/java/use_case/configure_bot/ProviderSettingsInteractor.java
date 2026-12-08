package use_case.configure_bot;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import use_case.opponent_action.OpponentUnavailableException;

/**
 * Applies provider selection and opt-in credential persistence for the opponent settings screen.
 */
public final class ProviderSettingsInteractor implements ProviderSettingsInputBoundary {
    private static final Pattern HTTP_FAILURE = Pattern.compile("^The LLM service answered with HTTP ([1-5][0-9]{2}):");
    private final ProviderSettingsDataAccessInterface dataAccess;
    private final ProviderSettingsOutputBoundary presenter;
    private long revision;

    public ProviderSettingsInteractor(ProviderSettingsDataAccessInterface dataAccess,
                                      ProviderSettingsOutputBoundary presenter) {
        this.dataAccess = dataAccess;
        this.presenter = presenter;
    }

    @Override
    public synchronized void load() {
        revision++;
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
        if (!refreshSavedKeys(selected)) {
            presenter.presentResult(selected, ProviderSettingsOutcome.KEY_LIST_LOAD_FAILED);
        }
    }

    @Override
    public synchronized void selectProvider(String name) {
        revision++;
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
        if (!refreshSavedKeys(name) && outcome == ProviderSettingsOutcome.PROVIDER_SELECTED) {
            outcome = ProviderSettingsOutcome.KEY_LIST_LOAD_FAILED;
        }
        presenter.presentResult(name, outcome);
    }

    @Override
    public synchronized void useKey(String name, char[] key, boolean remember) {
        applyKey(name, key, remember, () -> dataAccess.rememberApiKey(name, key));
    }

    @Override
    public synchronized void useKey(String provider, String keyName, char[] key, boolean remember) {
        final String label;
        try {
            label = remember ? SavedKeyName.normalize(keyName) : "";
        } catch (IllegalArgumentException invalidName) {
            revision++;
            presenter.presentResult(provider, ProviderSettingsOutcome.INVALID_KEY_NAME);
            return;
        }
        applyKey(provider, key, remember, () -> dataAccess.rememberApiKey(provider, label, key));
    }

    private void applyKey(String name, char[] key, boolean remember, Runnable save) {
        revision++;
        try {
            if (key == null || key.length == 0 || !dataAccess.setSessionApiKey(name, key)) {
                presenter.presentResult(name, ProviderSettingsOutcome.INVALID_KEY);
                return;
            }
        } catch (RuntimeException failure) {
            presenter.presentResult(name, ProviderSettingsOutcome.SESSION_KEY_SET_FAILED);
            return;
        }
        ProviderSettingsOutcome outcome = ProviderSettingsOutcome.SESSION_KEY_SET;
        if (remember) {
            try {
                save.run();
                outcome = ProviderSettingsOutcome.KEY_SAVED;
            } catch (RuntimeException failure) {
                outcome = ProviderSettingsOutcome.SESSION_KEY_SET_SAVE_FAILED;
            }
        }
        refreshSavedKeys(name);
        presenter.presentResult(name, outcome);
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

    @Override
    public void forgetSavedKey(String provider, String keyName) {
        changeCredential(provider, () -> dataAccess.forgetApiKey(provider, keyName),
                ProviderSettingsOutcome.SAVED_KEY_REMOVED,
                ProviderSettingsOutcome.SAVED_KEY_REMOVE_FAILED);
    }

    @Override
    public void selectSavedKey(String provider, String keyName) {
        changeCredential(provider, () -> dataAccess.selectSavedKey(provider, keyName),
                ProviderSettingsOutcome.SAVED_KEY_SELECTED,
                ProviderSettingsOutcome.SAVED_KEY_SELECTION_FAILED);
    }

    private synchronized void changeCredential(String provider, Runnable operation,
                                              ProviderSettingsOutcome success,
                                              ProviderSettingsOutcome failure) {
        revision++;
        ProviderSettingsOutcome outcome = success;
        try {
            operation.run();
        } catch (RuntimeException exception) {
            outcome = failure;
        }
        refreshSavedKeys(provider);
        presenter.presentResult(provider, outcome);
    }

    private boolean refreshSavedKeys(String provider) {
        List<String> keys;
        String selected;
        try {
            keys = List.copyOf(dataAccess.savedKeyNames(provider));
            selected = dataAccess.selectedKeyName(provider);
        } catch (RuntimeException failure) {
            presenter.presentSavedKeys(provider, List.of(), "");
            return false;
        }
        presenter.presentSavedKeys(provider, keys, selected);
        return true;
    }

    @Override
    public void testApi(String provider) {
        final long started;
        synchronized (this) {
            started = ++revision;
        }
        // Network I/O must not block a subsequent settings change. Only its current result is shown.
        ProviderSettingsOutcome outcome = ProviderSettingsOutcome.API_TEST_SUCCEEDED;
        int status = 0;
        try {
            dataAccess.testApi(provider);
        } catch (OpponentUnavailableException unavailable) {
            String detail = unavailable.getMessage() == null ? "" : unavailable.getMessage();
            Matcher http = HTTP_FAILURE.matcher(detail);
            if (http.find()) {
                status = Integer.parseInt(http.group(1));
            } else {
                outcome = failureCategory(detail);
            }
        } catch (RuntimeException unexpected) {
            outcome = ProviderSettingsOutcome.API_TEST_FAILED;
        }
        synchronized (this) {
            if (started != revision) {
                return;
            }
            if (status > 0) {
                presenter.presentHttpTestFailure(provider, status);
            } else {
                presenter.presentResult(provider, outcome);
            }
        }
    }

    // Exceptions from extension providers can include secrets. Expose only known categories.
    private static ProviderSettingsOutcome failureCategory(String detail) {
        if (detail.startsWith("No API key")) {
            return ProviderSettingsOutcome.API_TEST_KEY_MISSING;
        }
        if (detail.startsWith("The LLM service did not answer within")) {
            return ProviderSettingsOutcome.API_TEST_TIMEOUT;
        }
        if (detail.startsWith("The LLM service could not be reached")) {
            return ProviderSettingsOutcome.API_TEST_UNREACHABLE;
        }
        if (detail.startsWith("The LLM service sent a reply") || detail.startsWith("The model")
                || detail.startsWith("Gemini") || detail.startsWith("The LLM service gave no reply")) {
            return ProviderSettingsOutcome.API_TEST_INVALID_REPLY;
        }
        return ProviderSettingsOutcome.API_TEST_FAILED;
    }
}
