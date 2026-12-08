package view;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.ListCellRenderer;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicHTML;

import org.junit.jupiter.api.Test;

import interface_adapter.configure_bot.ProviderSettingsController;
import interface_adapter.configure_bot.ProviderSettingsPresenter;
import interface_adapter.configure_bot.ProviderSettingsViewModel;
import use_case.configure_bot.ProviderSettingsDataAccessInterface;
import use_case.configure_bot.ProviderSettingsInteractor;
import use_case.opponent_action.OpponentUnavailableException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpponentKeyPanelTest {
    private final TestProviders providers = new TestProviders();
    private final ProviderSettingsViewModel model = new ProviderSettingsViewModel();

    @Test
    void switchingProviderDiscardsDraftAndRoutesAllKeyActionsToTheSelectedProvider() throws Exception {
        OpponentKeyPanel panel = openPanel();

        onEdt(() -> {
            assertEquals("Anthropic", providerSelector(panel).getSelectedItem());
            assertTrue(passwordField(panel).echoCharIsSet());
            passwordField(panel).setText("fixture-a");
            click(panel, "Use for this session");
            assertFalse(providerSelector(panel).isEnabled());
            return null;
        });
        awaitIdle(panel);

        onEdt(() -> {
            rememberBox(panel).doClick(0);
            keyNameField(panel).setText("Unsubmitted");
            passwordField(panel).setText("unsubmitted-fixture");
            providerSelector(panel).setSelectedItem("Gemini");
            assertFalse(providerSelector(panel).isEnabled());
            return null;
        });
        awaitIdle(panel);

        onEdt(() -> {
            assertEquals("Gemini", providers.selectedProvider());
            assertEquals("Gemini", providers.savedProvider);
            assertEquals(0, passwordField(panel).getPassword().length);
            assertEquals("", keyNameField(panel).getText());
            assertFalse(rememberBox(panel).isSelected());
            assertEquals(passwordField(panel),
                    find(panel, JLabel.class, label -> "Gemini API key".equals(label.getText())).getLabelFor());
            assertEquals(List.of("Anthropic session fixture-a"), providers.calls);

            rememberBox(panel).doClick(0);
            keyNameField(panel).setText("Work");
            passwordField(panel).setText("fixture-g");
            click(panel, "Save and use key");
            return null;
        });
        awaitIdle(panel);

        onEdt(() -> {
            assertEquals(List.of("Anthropic session fixture-a", "Gemini session fixture-g",
                    "Gemini remember Work fixture-g"), providers.calls);
            assertEquals(List.of("Work"), savedKeyItems(panel));
            assertEquals("Work", savedKeySelector(panel).getSelectedItem());
            click(panel, "Clear session key");
            return null;
        });
        awaitIdle(panel);
        onEdt(() -> {
            click(panel, "Forget saved key");
            return null;
        });
        awaitIdle(panel);

        onEdt(() -> {
            assertEquals(List.of("Anthropic session fixture-a", "Gemini session fixture-g",
                    "Gemini remember Work fixture-g", "Gemini clear", "Gemini forget Work"), providers.calls);
            assertEquals(List.of(), savedKeyItems(panel));
            assertFalse(find(panel, JButton.class, button -> "Forget saved key".equals(button.getText())).isEnabled());
            return null;
        });
    }

    @Test
    void savedKeyDropdownIsScopedToTheProviderAndAppliesOrForgetsTheChosenName() throws Exception {
        providers.saved("Anthropic", "Personal", "Work");
        providers.saved("Gemini", "Lab");
        providers.active.put("Anthropic", "Work");
        OpponentKeyPanel panel = openPanel();

        onEdt(() -> {
            assertEquals(List.of("Personal", "Work"), savedKeyItems(panel));
            assertEquals("Work", savedKeySelector(panel).getSelectedItem());
            savedKeySelector(panel).setSelectedItem("Personal");
            assertFalse(savedKeySelector(panel).isEnabled());
            return null;
        });
        awaitIdle(panel);

        onEdt(() -> {
            assertEquals(List.of("Anthropic select Personal"), providers.calls);
            assertEquals("Personal", savedKeySelector(panel).getSelectedItem());
            providerSelector(panel).setSelectedItem("Gemini");
            return null;
        });
        awaitIdle(panel);

        onEdt(() -> {
            assertEquals(List.of("Lab"), savedKeyItems(panel));
            assertEquals(-1, savedKeySelector(panel).getSelectedIndex());
            assertFalse(find(panel, JButton.class, button -> "Forget saved key".equals(button.getText())).isEnabled());
            savedKeySelector(panel).setSelectedItem("Lab");
            return null;
        });
        awaitIdle(panel);

        onEdt(() -> {
            assertEquals("Lab", savedKeySelector(panel).getSelectedItem());
            click(panel, "Forget saved key");
            return null;
        });
        awaitIdle(panel);

        onEdt(() -> {
            assertEquals(List.of("Anthropic select Personal", "Gemini select Lab", "Gemini forget Lab"),
                    providers.calls);
            assertEquals(List.of(), savedKeyItems(panel));
            assertEquals(List.of("Personal", "Work"), providers.savedNames.get("Anthropic"));
            return null;
        });
    }

    @Test
    void savedKeyNamesThatLookLikeHtmlAreShownAsLiteralText() throws Exception {
        String name = "<html><b>Work</b>";
        providers.saved("Anthropic", name);
        providers.active.put("Anthropic", name);
        OpponentKeyPanel panel = openPanel();

        onEdt(() -> {
            JComboBox<?> selector = savedKeySelector(panel);
            @SuppressWarnings("unchecked")
            ListCellRenderer<Object> renderer = (ListCellRenderer<Object>) selector.getRenderer();
            JLabel shown = (JLabel) renderer.getListCellRendererComponent(new JList<>(), name, -1, false, false);
            assertEquals(name, shown.getText());
            assertNull(shown.getClientProperty(BasicHTML.propertyKey));
            return null;
        });
    }

    @Test
    void rememberingAKeyRequiresANameAndKeepsTheDraftUntilOneIsGiven() throws Exception {
        OpponentKeyPanel panel = openPanel();

        onEdt(() -> {
            rememberBox(panel).doClick(0);
            assertTrue(keyNameField(panel).isEnabled());
            keyNameField(panel).setText("   ");
            passwordField(panel).setText("fixture-a");
            click(panel, "Save and use key");
            assertTrue(statusShows(panel, "Enter a name for the saved key."));
            assertEquals("fixture-a", String.valueOf(passwordField(panel).getPassword()));
            assertTrue(providerSelector(panel).isEnabled());

            keyNameField(panel).setText(" Home ");
            click(panel, "Save and use key");
            assertEquals(0, passwordField(panel).getPassword().length);
            return null;
        });
        awaitIdle(panel);

        onEdt(() -> {
            assertEquals(List.of("Anthropic session fixture-a", "Anthropic remember Home fixture-a"), providers.calls);
            assertEquals("Home", savedKeySelector(panel).getSelectedItem());
            return null;
        });
    }

    @Test
    void testApiShowsProgressWithoutBlockingTheEventThreadThenReportsTheOutcome() throws Exception {
        OpponentKeyPanel panel = openPanel();

        providers.holdTest = new CountDownLatch(1);
        onEdt(() -> {
            click(panel, "Test API");
            return null;
        });
        assertTrue(providers.testStarted.await(5, TimeUnit.SECONDS), "connectivity check started");
        onEdt(() -> {
            assertTrue(statusShows(panel, "Testing connection…"));
            assertFalse(find(panel, JButton.class, button -> "Test API".equals(button.getText())).isEnabled());
            assertFalse(providerSelector(panel).isEnabled());
            return null;
        });
        providers.holdTest.countDown();
        awaitIdle(panel);
        onEdt(() -> {
            assertTrue(statusShows(panel, "API test succeeded."));
            return null;
        });

        providers.holdTest = null;
        providers.failTest = true;
        onEdt(() -> {
            click(panel, "Test API");
            return null;
        });
        awaitIdle(panel);
        onEdt(() -> {
            assertTrue(statusShows(panel, "API test failed."));
            return null;
        });
        assertEquals(List.of("Anthropic test", "Anthropic test"), providers.calls);
    }

    private OpponentKeyPanel openPanel() throws Exception {
        OpponentKeyPanel panel = onEdt(() -> {
            ProviderSettingsInteractor interactor = new ProviderSettingsInteractor(providers,
                    new ProviderSettingsPresenter(model));
            OpponentKeyPanel created = new OpponentKeyPanel(new ProviderSettingsController(interactor), model);
            assertTrue(statusShows(created, "Loading providers…"));
            assertFalse(providerSelector(created).isEnabled());
            return created;
        });
        awaitIdle(panel);
        return panel;
    }

    /** The panel enables its actions only after the background operation has finished and re-rendered. */
    private static void awaitIdle(OpponentKeyPanel panel) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        BooleanSupplier idle = () -> find(panel, JButton.class,
                button -> "Test API".equals(button.getText())).isEnabled();
        while (!onEdt(idle::getAsBoolean)) {
            assertTrue(System.nanoTime() < deadline, "settings operation completed");
            Thread.sleep(10);
        }
    }

    private static boolean statusShows(OpponentKeyPanel panel, String message) {
        return find(panel, JLabel.class, label -> message.equals(label.getText())) != null;
    }

    private static JComboBox<?> providerSelector(OpponentKeyPanel panel) {
        return labelled(panel, "LLM provider", JComboBox.class);
    }

    private static JComboBox<?> savedKeySelector(OpponentKeyPanel panel) {
        return labelled(panel, "Saved key", JComboBox.class);
    }

    private static List<Object> savedKeyItems(OpponentKeyPanel panel) {
        JComboBox<?> selector = savedKeySelector(panel);
        List<Object> items = new ArrayList<>();
        for (int index = 0; index < selector.getItemCount(); index++) {
            items.add(selector.getItemAt(index));
        }
        return items;
    }

    private static JPasswordField passwordField(OpponentKeyPanel panel) {
        return find(panel, JPasswordField.class, field -> true);
    }

    private static JTextField keyNameField(OpponentKeyPanel panel) {
        return labelled(panel, "Key name", JTextField.class);
    }

    private static JCheckBox rememberBox(OpponentKeyPanel panel) {
        return find(panel, JCheckBox.class, box -> "Remember on this device".equals(box.getText()));
    }

    private static <T> T labelled(OpponentKeyPanel panel, String caption, Class<T> type) {
        return type.cast(find(panel, JLabel.class, label -> caption.equals(label.getText())).getLabelFor());
    }

    private static void click(OpponentKeyPanel panel, String caption) {
        JButton button = find(panel, JButton.class, candidate -> caption.equals(candidate.getText()));
        assertTrue(button.isEnabled(), caption);
        button.doClick(0);
    }

    private static <T> T find(Container root, Class<T> type, Predicate<T> matches) {
        for (Component child : root.getComponents()) {
            if (type.isInstance(child) && matches.test(type.cast(child))) {
                return type.cast(child);
            }
            if (child instanceof Container) {
                T found = find((Container) child, type, matches);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static <T> T onEdt(Callable<T> operation) throws Exception {
        FutureTask<T> task = new FutureTask<>(operation);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    /** Records credential commands in memory. Every command must arrive off the event thread. */
    private static final class TestProviders implements ProviderSettingsDataAccessInterface {
        private final List<String> calls = Collections.synchronizedList(new ArrayList<>());
        private final Map<String, List<String>> savedNames = Collections.synchronizedMap(new HashMap<>());
        private final Map<String, String> active = Collections.synchronizedMap(new HashMap<>());
        private final CountDownLatch testStarted = new CountDownLatch(1);
        private volatile CountDownLatch holdTest;
        private volatile boolean failTest;
        private volatile String selected = "Anthropic";
        private volatile String savedProvider;

        void saved(String provider, String... names) {
            savedNames.put(provider, new ArrayList<>(List.of(names)));
        }

        @Override
        public List<String> providerNames() {
            assertFalse(SwingUtilities.isEventDispatchThread());
            return List.of("Anthropic", "Gemini");
        }

        @Override
        public String selectedProvider() {
            return selected;
        }

        @Override
        public void selectProvider(String name) {
            selected = name;
        }

        @Override
        public void saveSelectedProvider(String name) {
            assertFalse(SwingUtilities.isEventDispatchThread());
            savedProvider = name;
        }

        @Override
        public boolean setSessionApiKey(String name, char[] key) {
            assertFalse(SwingUtilities.isEventDispatchThread());
            active.remove(name);
            return calls.add(name + " session " + String.valueOf(key));
        }

        @Override
        public void clearSessionApiKey(String name) {
            assertFalse(SwingUtilities.isEventDispatchThread());
            calls.add(name + " clear");
        }

        @Override
        public void rememberApiKey(String name, char[] key) {
            throw new AssertionError("Saved keys must be named");
        }

        @Override
        public void forgetApiKey(String name) {
            throw new AssertionError("Forget must name the saved key");
        }

        @Override
        public List<String> savedKeyNames(String provider) {
            assertFalse(SwingUtilities.isEventDispatchThread());
            return List.copyOf(savedNames.getOrDefault(provider, List.of()));
        }

        @Override
        public String selectedKeyName(String provider) {
            return active.getOrDefault(provider, "");
        }

        @Override
        public void rememberApiKey(String provider, String keyName, char[] key) {
            assertFalse(SwingUtilities.isEventDispatchThread());
            calls.add(provider + " remember " + keyName + " " + String.valueOf(key));
            savedNames.computeIfAbsent(provider, ignored -> new ArrayList<>()).add(keyName);
            active.put(provider, keyName);
        }

        @Override
        public void selectSavedKey(String provider, String keyName) {
            assertFalse(SwingUtilities.isEventDispatchThread());
            calls.add(provider + " select " + keyName);
            active.put(provider, keyName);
        }

        @Override
        public void forgetApiKey(String provider, String keyName) {
            assertFalse(SwingUtilities.isEventDispatchThread());
            calls.add(provider + " forget " + keyName);
            savedNames.getOrDefault(provider, new ArrayList<>()).remove(keyName);
            active.remove(provider, keyName);
        }

        @Override
        public void testApi(String provider) throws OpponentUnavailableException {
            assertFalse(SwingUtilities.isEventDispatchThread());
            calls.add(provider + " test");
            testStarted.countDown();
            CountDownLatch hold = holdTest;
            if (hold != null) {
                try {
                    assertTrue(hold.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
            if (failTest) {
                throw new OpponentUnavailableException("Service rejected the request");
            }
        }
    }
}
