package view;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;

import interface_adapter.configure_bot.ConfigureBotController;
import interface_adapter.configure_bot.ConfigureBotViewModel;
import interface_adapter.configure_bot.ConfigureBotViewModelListener;
import interface_adapter.configure_bot.ConfigureState;
import interface_adapter.configure_bot.ProviderSettingsController;
import interface_adapter.configure_bot.ProviderSettingsViewModel;

/**
 * Edits the opponent profile provided by the configure-bot use case.
 */
public class BotSettingsView extends JPanel implements ConfigureBotViewModelListener {
    private final ConfigureBotViewModel model;
    private final JComboBox<String> style;
    private final JSlider aggression = new JSlider(0, 100, 50);
    private final JLabel percentage = new JLabel("50%");
    private final JLabel status = new JLabel(" ");
    private double selectedAggression = 0.5;

    public BotSettingsView(ConfigureBotController controller, ConfigureBotViewModel model,
                           List<String> styles) {
        this(controller, model, styles, null);
    }

    /**
     * Lets the player choose the opponent provider and manage its credentials.
     */
    public BotSettingsView(ConfigureBotController controller, ConfigureBotViewModel model,
                           List<String> styles,
                           ProviderSettingsController providers, ProviderSettingsViewModel
                                   providerModel) {
        this(controller, model, styles, new OpponentKeyPanel(providers, providerModel));
    }

    private BotSettingsView(ConfigureBotController controller, ConfigureBotViewModel model,
                            List<String> styles,
                            OpponentKeyPanel keyPanel) {
        super(new GridBagLayout());
        this.model = model;
        style = new JComboBox<>(styles.toArray(new String[0]));

        JLabel heading = new JLabel("Opponent settings");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 20f));
        JLabel styleLabel = new JLabel("Playing style");
        styleLabel.setLabelFor(style);
        JLabel aggressionLabel = new JLabel("Aggression");
        aggressionLabel.setLabelFor(aggression);
        JPanel sliderRow = new JPanel(new BorderLayout(8, 0));
        sliderRow.add(aggression, BorderLayout.CENTER);
        sliderRow.add(percentage, BorderLayout.LINE_END);

        JButton save = new JButton("Save");
        // Keep the original precision when only the playing style changes.
        save.addActionListener(event -> controller.execute((String)
                style.getSelectedItem(), selectedAggression));
        style.addActionListener(event -> status.setText(" "));
        aggression.addChangeListener(event -> {
            int percent = aggression.getValue();
            if (percent != Math.round(selectedAggression * 100)) {
                selectedAggression = percent / 100.0;
                percentage.setText(percent + "%");
                status.setText(" ");
            }
        });

        JPanel fields = new JPanel(new GridLayout(0, 1, 0, 4));
        fields.add(styleLabel);
        fields.add(style);
        fields.add(aggressionLabel);
        fields.add(sliderRow);
        fields.add(save);
        fields.add(status);

        JPanel form = new JPanel(new BorderLayout(0, 16));
        form.setBorder(BorderFactory.createEmptyBorder(16, 24, 16, 24));
        form.add(heading, BorderLayout.NORTH);
        form.add(fields, BorderLayout.CENTER);
        if (keyPanel != null) {
            form.add(keyPanel, BorderLayout.SOUTH);
        }
        add(form);
        model.addListener(this);
    }

    @Override
    public void stateChanged() {
        displaySettings(" ");
    }

    @Override
    public void settingsChanged() {
        displaySettings("Settings saved for the next hand.");
    }

    private void displaySettings(String message) {
        ConfigureState state = model.getState();
        String error = state.getConfigError();
        if (error != null && !error.isEmpty()) {
            status.setText(error);
            return;
        }
        // Older profiles can contain a style name outside the current list.
        style.getModel().setSelectedItem(state.getStyleName());
        selectedAggression = state.getAggression();
        aggression.setValue((int) Math.round(selectedAggression * 100));
        percentage.setText(BigDecimal.valueOf(selectedAggression).movePointRight(2)
                .stripTrailingZeros().toPlainString() + "%");
        status.setText(message);
    }
}
