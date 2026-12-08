package use_case.configure_bot;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import interface_adapter.configure_bot.ProviderSettingsPresenter;
import interface_adapter.configure_bot.ProviderSettingsViewModel;
import use_case.opponent_action.OpponentUnavailableException;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProviderSettingsInteractorTest {
    private final Store store = new Store();
    private final Output output = new Output();
    private final ProviderSettingsInteractor settings = new ProviderSettingsInteractor(store, output);
    private final char[] key = "example-secret".toCharArray();

    @Test
    void loadingPublishesTheAvailableProvidersAndActiveChoice() {
        settings.load();
        assertEquals(List.of("Anthropic", "Gemini"), output.names);
        assertEquals("Anthropic", output.selected);
        assertNull(output.outcome);
    }

    @Test
    void selectingUpdatesTheRunningOpponentBeforeSavingTheChoice() {
        settings.selectProvider("Gemini");
        assertEquals(List.of("select Gemini", "save Gemini"), store.calls);
        assertEquals("Gemini", output.selected);
        assertEquals(ProviderSettingsOutcome.PROVIDER_SELECTED, output.outcome);
    }

    @Test
    void failureSavingTheSelectionKeepsTheNewProviderActive() {
        store.failSave = true;
        settings.selectProvider("Gemini");
        assertEquals("Gemini", store.selected);
        assertEquals("Gemini", output.selected);
        assertEquals(ProviderSettingsOutcome.PROVIDER_SESSION_ONLY, output.outcome);

        settings.selectProvider("Unknown");
        assertEquals("Gemini", store.selected);
        assertEquals(List.of("select Gemini", "save Gemini"), store.calls);
        assertEquals(ProviderSettingsOutcome.PROVIDER_SELECTION_FAILED, output.outcome);
    }

    @Test
    void onlyAnExplicitRequestSavesAValidKey() {
        settings.useKey("Gemini", key, false);
        assertEquals(List.of("use Gemini"), store.calls);
        assertEquals(ProviderSettingsOutcome.SESSION_KEY_SET, output.outcome);

        settings.useKey("Gemini", key, true);
        assertEquals(List.of("use Gemini", "use Gemini", "remember Gemini"), store.calls);
        assertEquals(ProviderSettingsOutcome.KEY_SAVED, output.outcome);
        assertArrayEquals("example-secret".toCharArray(), key);
    }

    @Test
    void rejectedKeyDoesNotAttemptStorage() {
        settings.useKey("Gemini", "invalid".toCharArray(), true);
        assertEquals(List.of("use Gemini"), store.calls);
        assertEquals(ProviderSettingsOutcome.INVALID_KEY, output.outcome);

        settings.useKey("Gemini", null, true);
        assertEquals(List.of("use Gemini"), store.calls);
        assertEquals(ProviderSettingsOutcome.INVALID_KEY, output.outcome);
    }

    @Test
    void failedCredentialWriteLeavesTheSubmittedSessionKeyInUse() {
        store.failSave = true;
        settings.useKey("Gemini", key, true);
        assertEquals(List.of("use Gemini", "remember Gemini"), store.calls);
        assertArrayEquals(key, store.sessionKey);
        assertEquals("Gemini", output.provider);
        assertEquals(ProviderSettingsOutcome.SESSION_KEY_SET_SAVE_FAILED, output.outcome);
    }

    @Test
    void forgettingSavedCredentialsAndClearingTheSessionAreSeparateCommands() {
        settings.useKey("Gemini", key, false);
        settings.forgetSavedKey("Gemini");
        assertArrayEquals(key, store.sessionKey);
        assertEquals(ProviderSettingsOutcome.SAVED_KEY_REMOVED, output.outcome);

        settings.clearSessionKey("Gemini");
        assertNull(store.sessionKey);
        assertEquals(ProviderSettingsOutcome.SESSION_KEY_CLEARED, output.outcome);
        assertEquals(List.of("use Gemini", "forget Gemini", "clear Gemini"), store.calls);
    }

    @Test
    void savingWithAnInvalidLabelPreservesTheExistingSessionKey() {
        settings.useKey("Gemini", null, key, false);
        char[] replacement = "replacement".toCharArray();
        for (String label : new String[] {"   ", null, "two\nlines", "x".repeat(65)}) {
            settings.useKey("Gemini", label, replacement, true);
            assertEquals(ProviderSettingsOutcome.INVALID_KEY_NAME, output.outcome);
        }
        assertArrayEquals(key, store.sessionKey);
        assertEquals(List.of("use Gemini"), store.calls);
    }

    @Test
    void namedOperationsRefreshTheSelectorAndPreservePartialSaveSuccess() {
        ProviderSettingsViewModel model = new ProviderSettingsViewModel();
        ProviderSettingsInteractor named = new ProviderSettingsInteractor(store, new ProviderSettingsPresenter(model));
        named.load();
        named.useKey("Anthropic", " Travel ", key, true);
        named.useKey("Anthropic", "Work", key, true);
        assertEquals(List.of("Travel", "Work"), model.getState().savedKeyNames());
        assertEquals("Work", model.getState().selectedKeyName());

        named.selectSavedKey("Anthropic", "Travel");
        assertEquals("Travel", model.getState().selectedKeyName());
        named.forgetSavedKey("Anthropic", "Travel");
        assertEquals(List.of("Work"), model.getState().savedKeyNames());

        store.failSave = true;
        named.useKey("Anthropic", "Other", "replacement".toCharArray(), true);
        assertEquals(List.of("Work"), model.getState().savedKeyNames());
        assertEquals("", model.getState().selectedKeyName());
        assertEquals("Session key set. Could not save it on this device.", model.getState().message());
        assertArrayEquals("replacement".toCharArray(), store.sessionKey);
    }

    @Test
    void apiFailuresKeepTheStatusCodeAndDiscardProviderText() {
        ProviderSettingsViewModel model = new ProviderSettingsViewModel();
        ProviderSettingsInteractor tested = new ProviderSettingsInteractor(store, new ProviderSettingsPresenter(model));
        tested.load();
        tested.testApi("Anthropic");
        assertEquals("API test succeeded.", model.getState().message());
        store.testFailure = "The LLM service answered with HTTP 429: secret response text";
        tested.testApi("Anthropic");
        assertEquals("API test failed (HTTP 429). Check the rate limit or quota and try again later.",
                model.getState().message());
        store.testFailure = "secret exception message";
        tested.testApi("Anthropic");
        assertEquals("API test failed.", model.getState().message());
    }

    @Test
    void aLateTestResultCannotReplaceFeedbackAboutANewerKey() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        Store delayed = new Store() {
            @Override
            public void testApi(String provider) {
                started.countDown();
                try {
                    assertTrue(finish.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException exception) {
                    throw new AssertionError(exception);
                }
            }
        };
        ProviderSettingsInteractor tested = new ProviderSettingsInteractor(delayed, output);
        FutureTask<Void> probe = new FutureTask<>(() -> {
            tested.testApi("Gemini");
            return null;
        });
        new Thread(probe).start();
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS));
            tested.useKey("Gemini", null, key, false);
        } finally {
            finish.countDown();
        }
        probe.get(5, TimeUnit.SECONDS);
        assertEquals(ProviderSettingsOutcome.SESSION_KEY_SET, output.outcome);
    }

    private static class Store implements ProviderSettingsDataAccessInterface {
        private final List<String> calls = new ArrayList<>();
        private String selected = "Anthropic";
        private char[] sessionKey;
        private boolean failSave;
        private final List<String> labels = new ArrayList<>();
        private String choice = "";
        private String testFailure;

        @Override
        public List<String> providerNames() {
            return List.of("Anthropic", "Gemini");
        }

        @Override
        public String selectedProvider() {
            return selected;
        }

        @Override
        public void selectProvider(String name) {
            if (!providerNames().contains(name)) {
                throw new IllegalArgumentException();
            }
            calls.add("select " + name);
            selected = name;
        }

        @Override
        public void saveSelectedProvider(String name) {
            calls.add("save " + name);
            if (failSave) {
                throw new IllegalStateException();
            }
        }

        @Override
        public boolean setSessionApiKey(String name, char[] input) {
            calls.add("use " + name);
            if (input.length < 8) {
                return false;
            }
            choice = "";
            sessionKey = input.clone();
            return true;
        }

        @Override
        public void clearSessionApiKey(String name) {
            calls.add("clear " + name);
            sessionKey = null;
        }

        @Override
        public void rememberApiKey(String name, char[] input) {
            calls.add("remember " + name);
            if (failSave) {
                // Native diagnostics may contain a supplied credential.
                throw new IllegalStateException(String.valueOf(input));
            }
        }

        @Override
        public void rememberApiKey(String name, String label, char[] input) {
            rememberApiKey(name, input);
            labels.add(label);
            choice = label;
        }

        @Override
        public List<String> savedKeyNames(String provider) {
            return labels;
        }

        @Override
        public String selectedKeyName(String provider) {
            return choice;
        }

        @Override
        public void selectSavedKey(String provider, String label) {
            choice = label;
        }

        @Override
        public void forgetApiKey(String provider, String label) {
            labels.remove(label);
            if (label.equals(choice)) {
                choice = "";
            }
        }

        @Override
        public void testApi(String provider) throws OpponentUnavailableException {
            if (testFailure != null) {
                throw new OpponentUnavailableException(testFailure);
            }
        }

        @Override
        public void forgetApiKey(String name) {
            calls.add("forget " + name);
        }
    }

    private static final class Output implements ProviderSettingsOutputBoundary {
        private List<String> names;
        private String selected;
        private String provider;
        private ProviderSettingsOutcome outcome;

        @Override
        public void presentProviders(List<String> names, String selected) {
            this.names = names;
            this.selected = selected;
        }

        @Override
        public void presentResult(String provider, ProviderSettingsOutcome outcome) {
            this.provider = provider;
            this.outcome = outcome;
        }
    }
}
