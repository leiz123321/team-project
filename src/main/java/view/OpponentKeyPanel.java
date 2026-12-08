package view;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.HierarchyEvent;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import interface_adapter.configure_bot.ProviderSettingsController;
import interface_adapter.configure_bot.ProviderSettingsViewModel;

/**
 * Lets the player choose an opponent service, switch between its saved keys,
 * enter a new key, and check that the active key reaches the service.
 */
final class OpponentKeyPanel extends JPanel {
    private final ProviderSettingsController controller;
    private final ProviderSettingsViewModel model;
    private final JComboBox<String> provider = new JComboBox<>();
    private final JPanel providerRow = new JPanel(new BorderLayout(8, 0));
    private final JComboBox<String> savedKey = new JComboBox<>();
    private final JPanel savedKeyRow = new JPanel(new BorderLayout(8, 0));
    private final JLabel keyLabel = new JLabel("API key");
    private final JPasswordField input = new JPasswordField(24);
    private final JCheckBox remember = new JCheckBox("Remember on this device");
    private final JTextField keyName = new JTextField(16);
    private final JButton use = new JButton("Use for this session");
    private final JButton clear = new JButton("Clear session key");
    private final JButton forget = new JButton("Forget saved key");
    private final JButton test = new JButton("Test API");
    private final JLabel status = new JLabel();
    private List<String> displayedNames = List.of();
    private List<String> displayedKeyNames = List.of();
    private String selected = "";
    private String activeKeyName = "";
    private boolean rendering;
    private boolean busy;

    OpponentKeyPanel(ProviderSettingsController controller, ProviderSettingsViewModel model) {
        super(new BorderLayout(0, 4));
        this.controller = controller;
        this.model = model;

        JLabel providerLabel = new JLabel("LLM provider");
        providerLabel.setLabelFor(provider);
        providerRow.add(providerLabel, BorderLayout.LINE_START);
        providerRow.add(provider, BorderLayout.CENTER);
        JLabel savedKeyLabel = new JLabel("Saved key");
        savedKeyLabel.setLabelFor(savedKey);
        savedKeyRow.add(savedKeyLabel, BorderLayout.LINE_START);
        savedKeyRow.add(savedKey, BorderLayout.CENTER);
        // Saved names are player text. Show a name such as "<html>…" literally.
        DefaultListCellRenderer plainText = new DefaultListCellRenderer();
        plainText.putClientProperty("html.disable", Boolean.TRUE);
        savedKey.setRenderer(plainText);
        keyLabel.setLabelFor(input);
        JPanel selectors = new JPanel(new GridLayout(0, 1, 0, 4));
        selectors.add(providerRow);
        selectors.add(savedKeyRow);
        JPanel entry = new JPanel(new BorderLayout(0, 4));
        entry.add(selectors, BorderLayout.NORTH);
        entry.add(keyLabel, BorderLayout.CENTER);
        entry.add(input, BorderLayout.SOUTH);
        add(entry, BorderLayout.NORTH);

        JLabel keyNameLabel = new JLabel("Key name");
        keyNameLabel.setLabelFor(keyName);
        JPanel keyNameRow = new JPanel(new BorderLayout(8, 0));
        keyNameRow.add(keyNameLabel, BorderLayout.LINE_START);
        keyNameRow.add(keyName, BorderLayout.CENTER);
        JPanel actions = new JPanel(new GridLayout(0, 2, 8, 4));
        actions.add(remember);
        actions.add(keyNameRow);
        actions.add(use);
        actions.add(clear);
        actions.add(forget);
        actions.add(test);
        add(actions, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);

        provider.addActionListener(event -> {
            String requested = (String) provider.getSelectedItem();
            if (!rendering && !busy && requested != null && !requested.equals(selected)) {
                clearDraft();
                runInBackground(() -> controller.selectProvider(requested), "Selecting provider…");
            }
        });
        savedKey.addActionListener(event -> {
            String requested = (String) savedKey.getSelectedItem();
            if (!rendering && !busy && requested != null && !requested.equals(activeKeyName)) {
                String account = selected;
                runInBackground(() -> controller.selectSavedKey(account, requested),
                        "Switching saved key…");
            }
        });
        remember.addItemListener(event -> {
            use.setText(remember.isSelected() ? "Save and use key" : "Use for this session");
            keyName.setEnabled(remember.isEnabled() && remember.isSelected());
        });
        input.addActionListener(event -> use.doClick(0));
        keyName.addActionListener(event -> use.doClick(0));
        input.addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && !input.isShowing()) {
                clearDraft();
            }
        });
        use.addActionListener(event -> submit());
        clear.addActionListener(event -> {
            input.setText("");
            String account = selected;
            runInBackground(() -> controller.clearSessionKey(account), "Clearing session key…");
        });
        forget.setToolTipText("Remove the selected saved key from this device. "
                + "Any key entered for this session stays active.");
        forget.addActionListener(event -> {
            input.setText("");
            String account = selected;
            String name = activeKeyName;
            runInBackground(() -> controller.forgetSavedKey(account, name),
                    "Removing saved key…");
        });
        test.setToolTipText("Send a small request to check that the active key works.");
        test.addActionListener(event -> {
            String account = selected;
            runInBackground(() -> controller.testApi(account), "Testing connection…");
        });

        model.addPropertyChangeListener(event -> {
            if (SwingUtilities.isEventDispatchThread()) {
                render();
            } else {
                SwingUtilities.invokeLater(this::render);
            }
        });
        // Loading can read saved key metadata from disk.
        runInBackground(controller::load, "Loading providers…");
    }

    private void render() {
        ProviderSettingsViewModel.State state = model.getState();
        rendering = true;
        try {
            if (!displayedNames.equals(state.providerNames())) {
                displayedNames = state.providerNames();
                provider.setModel(new DefaultComboBoxModel<>(
                        displayedNames.toArray(new String[0])));
            }
            providerRow.setVisible(displayedNames.size() > 1);
            if (!selected.equals(state.selectedProvider())) {
                clearDraft();
                selected = state.selectedProvider();
            }
            provider.setSelectedItem(selected);
            keyLabel.setText(selected.isEmpty() ? "API key" : selected + " API key");

            if (!displayedKeyNames.equals(state.savedKeyNames())) {
                displayedKeyNames = state.savedKeyNames();
                savedKey.setModel(new DefaultComboBoxModel<>(
                        displayedKeyNames.toArray(new String[0])));
            }
            // A session-only key or a failed switch leaves no saved key shown as active.
            activeKeyName = state.selectedKeyName();
            if (displayedKeyNames.contains(activeKeyName)) {
                savedKey.setSelectedItem(activeKeyName);
            } else {
                activeKeyName = "";
                savedKey.setSelectedIndex(-1);
            }
            status.setText(state.message());
            enableControls(!busy && !selected.isEmpty());
        } finally {
            rendering = false;
        }
    }

    private void clearDraft() {
        input.setText("");
        keyName.setText("");
        remember.setSelected(false);
    }

    private void submit() {
        String account = selected;
        boolean save = remember.isSelected();
        String name = save ? keyName.getText().strip() : "";
        if (save && name.isEmpty()) {
            status.setText("Enter a name for the saved key.");
            keyName.requestFocusInWindow();
            return;
        }
        char[] key = input.getPassword();
        input.setText("");
        keyName.setText("");
        runInBackground(() -> {
            try {
                controller.useKey(account, name, key, save);
            } finally {
                Arrays.fill(key, '\0');
            }
        }, save ? "Saving key…" : "Setting session key…");
    }

    private void runInBackground(Runnable operation, String pendingMessage) {
        busy = true;
        enableControls(false);
        status.setText(pendingMessage);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                operation.run();
                return null;
            }

            @Override
            protected void done() {
                busy = false;
                render();
                try {
                    get();
                } catch (ExecutionException failure) {
                    status.setText("Could not complete this settings change.");
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    status.setText("Settings change interrupted.");
                }
            }
        }.execute();
    }

    private void enableControls(boolean enabled) {
        boolean hasSavedKeys = !displayedKeyNames.isEmpty();
        provider.setEnabled(enabled);
        savedKey.setEnabled(enabled && hasSavedKeys);
        input.setEnabled(enabled);
        remember.setEnabled(enabled);
        keyName.setEnabled(enabled && remember.isSelected());
        use.setEnabled(enabled);
        clear.setEnabled(enabled);
        forget.setEnabled(enabled && !activeKeyName.isEmpty());
        test.setEnabled(enabled);
    }
}
