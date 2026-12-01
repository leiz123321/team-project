package view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.HierarchyEvent;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicArrowButton;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicComboBoxUI;

import interface_adapter.configure_bot.ProviderSettingsController;
import interface_adapter.configure_bot.ProviderSettingsViewModel;
import view.ui.Palette;
import view.ui.Type;

/** Lets the player choose an opponent service and use or remember its credentials. */
final class OpponentKeyPanel extends JPanel {
    private static final Color INK = Palette.mix(Palette.GROUND, Palette.GOLD, 0.09);
    private static final Color OUTLINE = Palette.mix(Palette.GROUND, Palette.GOLD, 0.59);
    private final ProviderSettingsController controller;
    private final ProviderSettingsViewModel model;
    private final JComboBox<String> provider = new JComboBox<>();
    private final JPanel providerRow = new JPanel(new BorderLayout(0, 6));
    private final JLabel providerLabel = new JLabel("LLM provider");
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
    private float fontSize;

    OpponentKeyPanel(ProviderSettingsController controller, ProviderSettingsViewModel model) {
        super(new BorderLayout(0, 14));
        this.controller = controller;
        this.model = model;
        setOpaque(false);

        providerLabel.setLabelFor(provider);
        providerRow.setOpaque(false);
        providerRow.add(providerLabel, BorderLayout.NORTH);
        providerRow.add(provider, BorderLayout.CENTER);
        provider.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                return new BasicArrowButton(BasicArrowButton.SOUTH, INK, INK, Palette.GOLD, INK);
            }
        });
        provider.setForeground(Palette.IVORY);
        provider.setBackground(INK);
        outline(provider);
        keyLabel.setLabelFor(input);
        input.setBackground(INK);
        input.setForeground(Palette.IVORY);
        input.setCaretColor(Palette.GOLD);
        outline(input);
        JPanel keyField = new JPanel(new BorderLayout(0, 6));
        keyField.setOpaque(false);
        keyField.add(keyLabel, BorderLayout.NORTH);
        keyField.add(input, BorderLayout.CENTER);
        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        GridBagConstraints cell = new GridBagConstraints();
        cell.fill = GridBagConstraints.BOTH;
        cell.weightx = 1;
        cell.insets = new Insets(0, 0, 0, 14);
        fields.add(providerRow, cell);
        cell.weightx = 2;
        cell.insets = new Insets(0, 0, 0, 0);
        fields.add(keyField, cell);
        add(fields, BorderLayout.NORTH);

        JPanel actions = new JPanel(new GridLayout(1, 3, 8, 0));
        actions.setOpaque(false);
        for (JButton button : List.of(use, clear, forget)) {
            button.setUI(new BasicButtonUI());
            button.setBackground(button == use ? Palette.mix(INK, Palette.GOLD, 0.16) : INK);
            button.setForeground(button == use ? Palette.WARM_WHITE : Palette.IVORY);
            outline(button);
            actions.add(button);
        }
        remember.setOpaque(false);
        remember.setForeground(Palette.IVORY);
        JPanel submission = new JPanel(new BorderLayout(0, 14));
        submission.setOpaque(false);
        submission.add(remember, BorderLayout.NORTH);
        submission.add(actions, BorderLayout.CENTER);
        add(submission, BorderLayout.CENTER);
        providerLabel.setForeground(Palette.GOLD);
        keyLabel.setForeground(Palette.GOLD);
        status.setForeground(Palette.IVORY);
        add(status, BorderLayout.SOUTH);
        fitToScale(0.67);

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
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !input.isShowing()) {
                clearDraft();
            }
        });
        use.addActionListener(event -> submit());
        clear.addActionListener(event -> {
            input.setText("");
            controller.clearSessionKey(selected);
        });
        forget.setToolTipText("Remove the saved copy. Any key entered for this session stays active.");
        forget.addActionListener(event -> {
            input.setText("");
            String account = selected;
            runInBackground(() -> controller.forgetSavedKey(account), "Removing saved key…");
        });

        model.addPropertyChangeListener(event -> {
            if (SwingUtilities.isEventDispatchThread()) {
                render();
            }
            else {
                SwingUtilities.invokeLater(this::render);
            }
        });
        controller.load();
    }

    /** Uses the same typefaces and design scale as the screen behind the native controls. */
    void fitToScale(double scale) {
        float size = (float) Math.max(14, Math.round(28 * scale));
        if (size != fontSize) {
            fontSize = size;
            Font labelFont = Type.resized(Type.LABEL, size * 0.82);
            Font textFont = Type.resized(Type.FIGURE_SMALL, size);
            providerLabel.setFont(labelFont);
            keyLabel.setFont(labelFont);
            provider.setFont(textFont);
            for (JComponent component : List.of(remember, use, clear, forget)) {
                component.setFont(textFont);
            }
            input.setFont(input.getFont().deriveFont(size));
            status.setFont(Type.resized(Type.REMARK, size));
        }
    }

    private static void outline(JComponent component) {
        Border inset = BorderFactory.createEmptyBorder(6, 9, 6, 9);
        Border atRest = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(OUTLINE), inset);
        Border focused = BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Palette.GOLD), inset);
        component.setBorder(atRest);
        component.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                component.setBorder(focused);
            }

            @Override
            public void focusLost(FocusEvent event) {
                component.setBorder(atRest);
            }
        });
    }

    private void render() {
        ProviderSettingsViewModel.State state = model.getState();
        rendering = true;
        try {
            if (!displayedNames.equals(state.providerNames())) {
                displayedNames = state.providerNames();
                provider.setModel(new DefaultComboBoxModel<>(displayedNames.toArray(new String[0])));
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
        }
        finally {
            rendering = false;
        }
    }

    void clearDraft() {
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
            }
            finally {
                Arrays.fill(key, '\0');
            }
        };
        if (save) {
            runInBackground(submission, "Saving key…");
        }
        else {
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
                }
                catch (ExecutionException failure) {
                    status.setText("Could not complete this settings change.");
                }
                catch (InterruptedException failure) {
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
