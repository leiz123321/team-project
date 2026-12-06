package view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import interface_adapter.calculate_equity.CalculateEquityController;
import interface_adapter.calculate_equity.CalculateEquityState;
import interface_adapter.calculate_equity.CalculateEquityViewModel;
import interface_adapter.calculate_equity.RandomCards;

/**
 * The screen for entering cards and seeing the chance of winning. The user
 * picks two hole cards, up to five community cards, and optionally the
 * opponent's two cards from lists, or fills any group with random cards; the
 * presenter supplies the chances or the reason the cards cannot be used.
 */
public class EquityView extends JPanel {
    private static final int HOLE_SLOTS = 2;
    private static final int BOARD_SLOTS = 5;
    private static final int FLOP_END = 3;
    private static final int TURN_END = 4;
    private static final int BAR_SCALE = 1000;
    private static final int TEXT_WIDTH = 440;
    private static final String EMPTY_SLOT = "";
    private static final String NOTHING = "—";
    private static final Color RED_SUIT = new Color(0xC6, 0x28, 0x28);
    private static final Color ERROR = new Color(0xB0, 0x00, 0x20);
    private static final Color WIN = new Color(0x2E, 0x7D, 0x32);
    private static final Color TIE = new Color(0x75, 0x75, 0x75);
    private static final Color LOSE = new Color(0xC6, 0x28, 0x28);

    private final CalculateEquityController controller;
    private final RandomCards randomCards;
    private final List<JComboBox<String>> holeSlots = new ArrayList<>();
    private final List<JComboBox<String>> opponentSlots = new ArrayList<>();
    private final List<JComboBox<String>> boardSlots = new ArrayList<>();
    private final JButton calculate = new JButton("Calculate");
    private final JButton clear = new JButton("Clear");
    private final JLabel feedback = new JLabel(" ");
    private final List<CardGraphic> shownHole = cardGraphics("shown-hole", HOLE_SLOTS);
    private final List<CardGraphic> shownOpponent = cardGraphics("shown-opponent", HOLE_SLOTS);
    private final List<CardGraphic> shownBoard = cardGraphics("shown-board", BOARD_SLOTS);
    private final JPanel opponentGroup = cardGroup("vs", this.shownOpponent);
    private final JPanel cardRow = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
    private final JLabel situation = new JLabel(" ");
    private final JLabel handInfo = new JLabel(" ");
    private final JProgressBar winBar = bar(WIN);
    private final JProgressBar tieBar = bar(TIE);
    private final JProgressBar loseBar = bar(LOSE);
    private final JLabel winText = new JLabel(NOTHING);
    private final JLabel tieText = new JLabel(NOTHING);
    private final JLabel loseText = new JLabel(NOTHING);
    private final JLabel equity = new JLabel(" ");
    private final JLabel method = new JLabel(" ");
    private final Color normalText = this.feedback.getForeground();
    private boolean busy;

    /**
     * Creates the screen.
     *
     * @param model       the view model the presenter publishes to
     * @param controller  passes the chosen cards to the use case
     * @param randomCards picks the cards for the "Random" buttons
     */
    public EquityView(CalculateEquityViewModel model, CalculateEquityController controller,
                      RandomCards randomCards) {
        super(new BorderLayout(10, 10));
        this.controller = controller;
        this.randomCards = randomCards;
        setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));

        JPanel top = new JPanel();
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
        JLabel heading = new JLabel("Chance of winning");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 20f));
        top.add(heading);
        top.add(new JLabel(wrapped("Choose your two hole cards and, if you like, " +
                "the community cards: three for the flop, then the turn and the river. " +
                "Leave the opponent's cards empty to play against any two cards you cannot " +
                "see, or choose them to play against that hand.")));
        add(top, BorderLayout.NORTH);

        for (int i = 1; i <= HOLE_SLOTS; i++) {
            this.holeSlots.add(slot("hole-" + i));
            this.opponentSlots.add(slot("opponent-" + i));
        }
        for (int i = 1; i <= BOARD_SLOTS; i++) {
            this.boardSlots.add(slot("board-" + i));
        }
        JPanel entry = new JPanel(new GridBagLayout());
        entry.setAlignmentX(LEFT_ALIGNMENT);
        addEntryRow(entry, "Your cards:", "hole", this.holeSlots);
        addEntryRow(entry, "Opponent's cards:", "opponent",
                this.opponentSlots, new JLabel("optional"));
        addEntryRow(entry, "Flop:", "flop",
                this.boardSlots.subList(0, FLOP_END));
        addEntryRow(entry, "Turn:", "turn",
                this.boardSlots.subList(FLOP_END, TURN_END));
        addEntryRow(entry, "River:", "river",
                this.boardSlots.subList(TURN_END, BOARD_SLOTS));

        JPanel center = new JPanel();
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
        center.add(entry);
        center.add(row(this.calculate, this.clear));
        center.add(row(this.feedback));
        center.add(results());
        add(center, BorderLayout.CENTER);

        this.calculate.addActionListener(event -> calculate());
        this.clear.addActionListener(event -> clear());

        model.addPropertyChangeListener(event -> {
            CalculateEquityState next = model.getState();
            if (SwingUtilities.isEventDispatchThread()) {
                show(next);
            } else {
                SwingUtilities.invokeLater(() -> show(next));
            }
        });
        show(model.getState());
    }

    /**
     * Adds one row of card slots: a label, the slots, a "Random" button that
     * fills them, and anything else given.
     */
    private void addEntryRow(JPanel entry, String label, String group,
                             List<JComboBox<String>> slots, Component... extras) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = entry.getComponentCount() / 2;
        constraints.anchor = GridBagConstraints.WEST;
        constraints.insets = new Insets(0, 5, 0, 6);
        entry.add(new JLabel(label), constraints);

        JButton random = new JButton("Random");
        random.setName("random-" + group);
        random.setMargin(new Insets(2, 8, 2, 8));
        random.addActionListener(event -> fillAtRandom(slots));
        List<Component> parts = new ArrayList<>(slots);
        parts.add(random);
        parts.addAll(List.of(extras));
        // Slots take up the spare width, so the rows line up on the left with the buttons below.
        constraints.gridx = 1;
        constraints.weightx = 1;
        constraints.insets = new Insets(0, 0, 0, 0);
        entry.add(row(parts.toArray(new Component[0])), constraints);
    }

    /**
     * Fills the given slots with random cards that are not chosen in any
     * other slot. Cards already in these slots may be picked again.
     */
    private void fillAtRandom(List<JComboBox<String>> slots) {
        List<String> taken = new ArrayList<>();
        for (List<JComboBox<String>> group : List.of(this.holeSlots,
                this.opponentSlots, this.boardSlots)) {
            for (JComboBox<String> slot : group) {
                if (!slots.contains(slot)) {
                    taken.add((String) slot.getSelectedItem());
                }
            }
        }
        List<String> picked = this.randomCards.pick(slots.size(), taken);
        for (int i = 0; i < slots.size(); i++) {
            slots.get(i).setSelectedItem(picked.get(i));
        }
    }

    private JPanel results() {
        JPanel chances = new JPanel(new GridBagLayout());
        addChanceRow(chances, 0, "Win", this.winBar, this.winText);
        addChanceRow(chances, 1, "Tie", this.tieBar, this.tieText);
        addChanceRow(chances, 2, "Lose", this.loseBar, this.loseText);

        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("Your chances"),
                BorderFactory.createEmptyBorder(4, 8, 6, 8)));
        panel.setAlignmentX(LEFT_ALIGNMENT);
        this.cardRow.add(cardGroup("You", this.shownHole));
        this.cardRow.add(this.opponentGroup);
        this.cardRow.add(cardGroup("Board", this.shownBoard));
        for (JComponent component : List.<JComponent>of(this.cardRow, this.situation, 
                this.handInfo, chances, this.equity, this.method)) {
            component.setAlignmentX(LEFT_ALIGNMENT);
            panel.add(component);
        }
        return panel;
    }

    private static List<CardGraphic> cardGraphics(String name, int count) {
        List<CardGraphic> graphics = new ArrayList<>();
        for (int i = 1; i <= count; i++) {
            CardGraphic graphic = new CardGraphic();
            graphic.setName(name + "-" + i);
            graphics.add(graphic);
        }
        return graphics;
    }

    /** 
     * Lays out a caption followed by a group of cards, 
     * with room after it for the next group. 
     */
    private static JPanel cardGroup(String caption, List<CardGraphic> graphics) {
        JPanel group = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 2));
        group.add(new JLabel(caption));
        for (CardGraphic graphic : graphics) {
            group.add(graphic);
        }
        group.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        return group;
    }

    /** 
     * Shows the given cards in the graphics, in order, and empty slots in the rest.
     */
    private static void showCards(List<CardGraphic> graphics, List<String> cardTexts) {
        for (int i = 0; i < graphics.size(); i++) {
            if (i < cardTexts.size()) {
                graphics.get(i).showCard(cardTexts.get(i));
            }
            else {
                graphics.get(i).showEmpty();
            }
        }
    }

    private static void addChanceRow(JPanel panel, int row, String name, 
                                     JProgressBar bar, JLabel value) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = row;
        constraints.insets = new Insets(3, 0, 3, 10);
        constraints.anchor = GridBagConstraints.WEST;
        constraints.gridx = 0;
        panel.add(new JLabel(name), constraints);
        constraints.gridx = 1;
        constraints.weightx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        panel.add(bar, constraints);
        constraints.gridx = 2;
        constraints.weightx = 0;
        constraints.fill = GridBagConstraints.NONE;
        panel.add(value, constraints);
    }

    private static JProgressBar bar(Color color) {
        JProgressBar bar = new JProgressBar(0, BAR_SCALE);
        bar.setForeground(color);
        return bar;
    }

    private static JComboBox<String> slot(String name) {
        List<String> choices = new ArrayList<>();
        choices.add(EMPTY_SLOT);
        choices.addAll(CalculateEquityViewModel.CARD_CHOICES);
        JComboBox<String> box = new JComboBox<>(choices.toArray(new String[0]));
        box.setName(name);
        box.setPrototypeDisplayValue("10♠  ");
        box.setMaximumRowCount(16);
        box.setRenderer(new CardRenderer());
        return box;
    }

    private static JPanel row(Component... components) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEADING, 5, 3));
        row.setAlignmentX(LEFT_ALIGNMENT);
        for (Component component : components) {
            row.add(component);
        }
        return row;
    }

    private static String wrapped(String text) {
        return "<html><body style='width: " + TEXT_WIDTH + "px'>" + text + "</body></html>";
    }

    private static List<String> selected(List<JComboBox<String>> slots) {
        List<String> texts = new ArrayList<>();
        for (JComboBox<String> slot : slots) {
            texts.add((String) slot.getSelectedItem());
        }
        return texts;
    }

    // The flop takes a moment to count, so the use case runs off the event thread.
    private void calculate() {
        if (this.busy) {
            return;
        }
        List<String> hole = selected(this.holeSlots);
        List<String> board = selected(this.boardSlots);
        List<String> opponent = selected(this.opponentSlots);
        this.busy = true;
        this.calculate.setEnabled(false);
        this.feedback.setForeground(this.normalText);
        this.feedback.setText("Working it out…");
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                controller.execute(hole, board, opponent);
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showProblem("The calculation was interrupted.");
                } catch (ExecutionException exception) {
                    showProblem("Could not work out the chances: " +
                            exception.getCause().getMessage());
                }
                busy = false;
                calculate.setEnabled(true);
            }
        }.execute();
    }

    private void clear() {
        for (List<JComboBox<String>> group : List.of(this.holeSlots,
                this.opponentSlots, this.boardSlots)) {
            for (JComboBox<String> slot : group) {
                slot.setSelectedIndex(0);
            }
        }
        show(CalculateEquityState.empty());
    }

    private void showProblem(String text) {
        this.feedback.setForeground(ERROR);
        this.feedback.setText(text);
    }

    private void show(CalculateEquityState state) {
        if (state.getErrorMessage().isEmpty()) {
            this.feedback.setForeground(this.normalText);
            this.feedback.setText(" ");
        } else {
            showProblem(state.getErrorMessage());
        }
        boolean result = state.hasResult();
        showCards(this.shownHole, state.getHoleCards());
        showCards(this.shownOpponent, state.getOpponentCards());
        showCards(this.shownBoard, state.getBoardCards());
        this.opponentGroup.setVisible(!state.getOpponentCards().isEmpty());
        this.cardRow.setToolTipText(result ? state.getCards() : null);
        this.situation.setText(result ? state.getSituation() : " ");
        // Before the flop the state describes the starting hand; after it, the hand the cards make.
        String info = state.getHandName().isEmpty() ? state.getStartingHand() : state.getHandName();
        this.handInfo.setText(result && !info.isEmpty() ? info : " ");
        this.winBar.setValue(scaled(state.getWin()));
        this.tieBar.setValue(scaled(state.getTie()));
        this.loseBar.setValue(scaled(state.getLose()));
        this.winText.setText(result ? state.getWinText() : NOTHING);
        this.tieText.setText(result ? state.getTieText() : NOTHING);
        this.loseText.setText(result ? state.getLoseText() : NOTHING);
        this.equity.setText(result ? "Expected share of the pot:  " + state.getEquityText() : " ");
        // Two blank lines keep room for the explanation,
        // so the window is sized for a result from the start.
        this.method.setText(wrapped(result ? state.getMethod() : "&nbsp;<br>&nbsp;"));
    }

    private static int scaled(double chance) {
        return (int) Math.round(chance * BAR_SCALE);
    }

    /**
     * Shows an empty slot as a dash and the red suits in red, both in the open
     * list and in the closed box. A highlighted card keeps the highlight colour.
     */
    private static final class CardRenderer extends DefaultListCellRenderer {
        private boolean redSuit;

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            String text = NOTHING;
            if (value != null && !value.toString().isEmpty()) {
                text = value.toString();
            }
            this.redSuit = !isSelected && (text.endsWith("♥") || text.endsWith("♦"));
            super.getListCellRendererComponent(list, text, index, isSelected, cellHasFocus);
            return this;
        }

        // The closed box sets its own text colour after asking for this
        // component, so a red card would turn black without this.
        @Override
        public void setForeground(Color color) {
            super.setForeground(this.redSuit ? RED_SUIT : color);
        }
    }
}
