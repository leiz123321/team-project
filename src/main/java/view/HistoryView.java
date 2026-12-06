package view;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;

import interface_adapter.view_history.ViewHistoryController;
import interface_adapter.view_history.ViewHistoryState;
import interface_adapter.view_history.ViewHistoryViewModel;

/**
 * The screen for reviewing past hands. The list on the left shows every hand
 * played, newest first; selecting one shows its cards, every action, and the
 * outcome on the right. The list is loaded again each time the screen opens.
 */
public class HistoryView extends JPanel {
    private static final int LIST_WIDTH = 300;
    private static final int ACTION_ROWS = 14;

    private final ViewHistoryController controller;
    private final DefaultListModel<String> rows = new DefaultListModel<>();
    private final JList<String> hands = new JList<>(this.rows);
    private final JLabel message = new JLabel(" ");
    private final JLabel title = new JLabel(" ");
    private final JLabel yourCards = new JLabel(" ");
    private final JLabel opponentCards = new JLabel(" ");
    private final JLabel boardCards = new JLabel(" ");
    private final JTextArea actions = new JTextArea(ACTION_ROWS, 30);
    private final JLabel outcome = new JLabel(" ");
    private ViewHistoryState shown = ViewHistoryState.empty();
    private boolean updating;

    /**
     * Creates the screen.
     *
     * @param model the view model the presenter publishes to
     * @param controller passes the user's requests to the use case
     */
    public HistoryView(ViewHistoryViewModel model, ViewHistoryController controller) {
        super(new BorderLayout(10, 10));
        this.controller = controller;
        setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));

        JLabel heading = new JLabel("Hand history");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 20f));
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(event -> refresh());
        JPanel top = new JPanel(new BorderLayout());
        top.add(heading, BorderLayout.WEST);
        top.add(refresh, BorderLayout.EAST);
        top.add(this.message, BorderLayout.SOUTH);
        add(top, BorderLayout.NORTH);

        this.hands.setName("hand-list");
        this.hands.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        this.hands.setFont(new Font(Font.MONOSPACED, Font.PLAIN, this.hands.getFont().getSize()));
        this.hands.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting() && !this.updating) {
                select(this.hands.getSelectedIndex());
            }
        });
        JScrollPane list = new JScrollPane(this.hands);
        list.setPreferredSize(new Dimension(LIST_WIDTH, 0));
        list.setBorder(BorderFactory.createTitledBorder("Hands played"));
        add(list, BorderLayout.WEST);
        add(details(), BorderLayout.CENTER);

        model.addPropertyChangeListener(event -> {
            ViewHistoryState next = model.getState();
            if (SwingUtilities.isEventDispatchThread()) {
                show(next);
            }
            else {
                SwingUtilities.invokeLater(() -> show(next));
            }
        });
        show(model.getState());
    }

    /** Loads the list of hands again, for example when the screen opens. */
    public void refresh() {
        this.controller.showList();
    }

    private JPanel details() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Selected hand"),
                BorderFactory.createEmptyBorder(4, 8, 6, 8)));
        this.title.setFont(this.title.getFont().deriveFont(Font.BOLD, 15f));
        this.outcome.setFont(this.outcome.getFont().deriveFont(Font.BOLD));
        this.actions.setName("hand-actions");
        this.actions.setEditable(false);
        this.actions.setLineWrap(true);
        this.actions.setWrapStyleWord(true);
        JScrollPane actionScroll = new JScrollPane(this.actions);
        actionScroll.setBorder(BorderFactory.createTitledBorder("Actions"));
        JPanel outcomeRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 4));
        outcomeRow.add(this.outcome);
        for (JComponent component : List.<JComponent>of(this.title, this.yourCards,
                this.opponentCards,
                this.boardCards, actionScroll, outcomeRow)) {
            component.setAlignmentX(LEFT_ALIGNMENT);
            panel.add(component);
        }
        return panel;
    }

    private void select(int index) {
        if (index >= 0 && index < this.shown.getHandIds().size()) {
            String id = this.shown.getHandIds().get(index);
            if (!id.equals(this.shown.getSelectedHandId())) {
                this.controller.showHand(id);
            }
        }
    }

    private void show(ViewHistoryState state) {
        this.shown = state;
        // Changing the list fires selection events; they must not ask for a hand again.
        this.updating = true;
        try {
            if (!this.rowsMatch(state.getRows())) {
                this.rows.clear();
                for (String row : state.getRows()) {
                    this.rows.addElement(row);
                }
            }
            int selected = state.getHandIds().indexOf(state.getSelectedHandId());
            if (state.hasSelection() && selected >= 0) {
                this.hands.setSelectedIndex(selected);
            }
            else {
                this.hands.clearSelection();
            }
        }
        finally {
            this.updating = false;
        }
        this.message.setText(textOrSpace(state.getMessage()));
        this.title.setText(textOrSpace(state.getTitle()));
        this.yourCards.setText(textOrSpace(state.getYourCards()));
        this.opponentCards.setText(textOrSpace(state.getOpponentCards()));
        this.boardCards.setText(textOrSpace(state.getBoardCards()));
        this.actions.setText(String.join("\n", state.getActions()));
        this.actions.setCaretPosition(0);
        this.outcome.setText(textOrSpace(state.getOutcome()));
    }

    private boolean rowsMatch(List<String> next) {
        if (next.size() != this.rows.size()) {
            return false;
        }
        for (int i = 0; i < next.size(); i++) {
            if (!next.get(i).equals(this.rows.get(i))) {
                return false;
            }
        }
        return true;
    }

    /** An empty label collapses, so a blank text keeps the layout steady. */
    private static String textOrSpace(String text) {
        if (text.isEmpty()) {
            return " ";
        }
        return text;
    }
}
