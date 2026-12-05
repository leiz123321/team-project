package view;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.HierarchyEvent;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import interface_adapter.configure_bot.ProviderSettingsController;
import interface_adapter.configure_bot.ProviderSettingsViewModel;

/**
 * Lets the player choose an opponent service and use or remember its credentials.
 */
final class OpponentKeyPanel extends JPanel {
    private final ProviderSettingsController controller;
    private final ProviderSettingsViewModel model;
    private final JComboBox<String> provider = new JComboBox<>();
    private final JPanel providerRow = new JPanel(new BorderLayout(8, 0));
    private final JLabel keyLabel = new JLabel("API key");
    private final JPasswordField input = new JPasswordField(24);
    private final JCheckBox remember = new JCheckBox("Remember on this device");
    private final JButton use = new JButton("Use for this session");
    private final JButton clear = new JButton("Clear session key");
    private final JButton forget = new JButton("Forget saved key");
    private final JLabel status = new JLabel();
    private List<String> displayedNames = List.of();
    private String selected = "";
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
        keyLabel.setLabelFor(input);
        JPanel entry = new JPanel(new BorderLayout(0, 4));
        entry.add(providerRow, BorderLayout.NORTH);
        entry.add(keyLabel, BorderLayout.CENTER);
        entry.add(input, BorderLayout.SOUTH);
        add(entry, BorderLayout.NORTH);

        JPanel actions = new JPanel(new GridLayout(0, 2, 8, 4));
        actions.add(remember);
        actions.add(use);
        actions.add(clear);
        actions.add(forget);
        add(actions, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);

        provider.addActionListener(event -> {
            String requested = (String) provider.getSelectedItem();
            if (!rendering && !busy && requested != null && !requested.equals(selected)) {
                clearDraft();
                runInBackground(() -> controller.selectProvider(requested), "Selecting provider…");
            }
        });
        remember.addItemListener(event ->
                use.setText(remember.isSelected() ? "Save and use key" : "Use for this session"));
        input.addActionListener(event -> use.doClick(0));
        input.addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0
                    && !input.isShowing()) {
                clearDraft();
            }
        });
        use.addActionListener(event -> submit());
        clear.addActionListener(event -> {
            input.setText("");
            controller.clearSessionKey(selected);
        });
        forget.setToolTipText("Remove the saved copy. " +
                "Any key entered for this session stays active.");
        forget.addActionListener(event -> {
            input.setText("");
            String account = selected;
            runInBackground(() -> controller.forgetSavedKey(account),
                    "Removing saved key…");
        });

        model.addPropertyChangeListener(event -> {
            if (SwingUtilities.isEventDispatchThread()) {
                render();
            } else {
                SwingUtilities.invokeLater(this::render);
            }
        });
        controller.load();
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
            status.setText(state.message());
            enableControls(!busy && !selected.isEmpty());
        } finally {
            rendering = false;
        }
    }

    private void clearDraft() {
        input.setText("");
        remember.setSelected(false);
    }

    private void submit() {
        String account = selected;
        boolean save = remember.isSelected();
        char[] key = input.getPassword();
        input.setText("");
        Runnable submission = () -> {
            try {
                controller.useKey(account, key, save);
            } finally {
                Arrays.fill(key, '\0');
            }
        };
        if (save) {
            runInBackground(submission, "Saving key…");
        } else {
            submission.run();
        }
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
        provider.setEnabled(enabled);
        input.setEnabled(enabled);
        remember.setEnabled(enabled);
        use.setEnabled(enabled);
        clear.setEnabled(enabled);
        forget.setEnabled(enabled);
    }
}
