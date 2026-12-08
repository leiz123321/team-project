package view;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

import interface_adapter.opponent_action.OpponentActionController;
import interface_adapter.player_action.PlayerActionController;
import interface_adapter.start_hand.StartHandController;
import interface_adapter.table.CardIds;
import interface_adapter.table.TableEventView;
import interface_adapter.table.TableState;
import interface_adapter.table.TableViewModel;

/**
 * A two-seat table. Presenters supply the cards, betting limits and turn order.
 * Cards are drawn with {@link CardGraphic}: the computer's hidden cards face
 * down, and community cards not yet dealt as empty slots.
 */
public class GameTableView extends JPanel {
    private static final int HOLE_CARDS = 2;
    private static final int BOARD_CARDS = 5;

    private final PlayerActionController player;
    private final OpponentActionController opponent;
    private final JButton deal = new JButton("New Hand");
    private final JButton retry = new JButton("Retry computer turn");
    private final JButton fold = new JButton("Fold");
    private final JButton check = new JButton("Check");
    private final JButton call = new JButton("Call");
    private final JButton bet = new JButton("Bet");
    private final JButton raise = new JButton("Raise");
    private final JTextField amount = new JTextField(5);
    private final JButton low = new JButton("Low");
    private final JButton allIn = new JButton("All In");
    private final JLabel wagerLabel = new JLabel("Round total");
    private final JLabel heading = new JLabel();
    private final JLabel turn = new JLabel();
    private final JLabel yourSeat = new JLabel();
    private final JLabel otherSeat = new JLabel();
    private final JLabel opponentMode = new JLabel();
    private String configuredMode = "—";
    private String lastMoveSource = "";
    private long modeRequest;
    private final List<CardGraphic> yourCards = cardGraphics("your-card", HOLE_CARDS);
    private final List<CardGraphic> computerCards = cardGraphics("computer-card", HOLE_CARDS);
    private final List<CardGraphic> boardCards = cardGraphics("board-card", BOARD_CARDS);
    private final JLabel pot = new JLabel();
    private final JLabel message = new JLabel();
    private final JLabel feedback = new JLabel(" ");
    private final JTextArea history = new JTextArea(6, 44);
    private TableState table;
    private boolean busy;

    public GameTableView(TableViewModel model, StartHandController start,
                         PlayerActionController player, OpponentActionController opponent) {
        super(new BorderLayout(10, 10));
        this.player = player;
        this.opponent = opponent;
        this.table = model.getState();
        setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));

        JPanel top = new JPanel(new BorderLayout(16, 0));
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 20f));
        top.add(heading, BorderLayout.WEST);
        top.add(deal, BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        JPanel cards = new JPanel(new GridBagLayout());
        JPanel computerDetails = new JPanel();
        computerDetails.setLayout(new BoxLayout(computerDetails, BoxLayout.Y_AXIS));
        computerDetails.add(otherSeat);
        computerDetails.add(opponentMode);
        addTableRow(cards, 0, "Computer:", computerCards, computerDetails);
        addTableRow(cards, 1, "Community cards:", boardCards);
        GridBagConstraints potPlace = new GridBagConstraints();
        potPlace.gridy = 2;
        potPlace.gridwidth = 2;
        potPlace.anchor = GridBagConstraints.WEST;
        potPlace.insets = new Insets(4, 0, 4, 0);
        cards.add(pot, potPlace);
        addTableRow(cards, 3, "You:", yourCards, yourSeat);
        JPanel center = new JPanel(new BorderLayout(8, 8));
        center.add(cards, BorderLayout.NORTH);
        history.setEditable(false);
        history.setLineWrap(true);
        history.setWrapStyleWord(true);
        JScrollPane scroll = new JScrollPane(history);
        scroll.setBorder(BorderFactory.createTitledBorder("This hand"));
        center.add(scroll, BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);

        JPanel controls = new JPanel();
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.add(turn);
        controls.add(message);
        controls.add(feedback);
        controls.add(row(fold, check, call, retry));
        controls.add(row(wagerLabel, amount, low, allIn, bet, raise));
        wagerLabel.setLabelFor(amount);
        add(controls, BorderLayout.SOUTH);

        deal.addActionListener(event -> {
            boolean newMatch = table.getHandNumber() == 0 || table.isMatchOver();
            runAction(() -> start.execute(newMatch));
        });
        fold.addActionListener(event -> runAction(player::fold));
        check.addActionListener(event -> runAction(player::check));
        call.addActionListener(event -> runAction(player::call));
        low.setToolTipText("Set the round total to the minimum legal wager");
        allIn.setToolTipText("Set the round total to all your chips");
        low.addActionListener(event -> amount.setText(Integer.toString(table.getMinWager())));
        allIn.addActionListener(event -> amount.setText(Integer.toString(table.getMaxWager())));
        bet.addActionListener(event -> submitWager(PlayerActionController.BET));
        raise.addActionListener(event -> submitWager(PlayerActionController.RAISE));
        retry.addActionListener(event -> runAction(opponent::execute));

        model.addPropertyChangeListener(event -> {
            TableState next = model.getState();
            if (SwingUtilities.isEventDispatchThread()) {
                receive(next);
            } else {
                SwingUtilities.invokeLater(() -> receive(next));
            }
        });
        receive(table);
    }

    /**
     * Adds a row to the table: a caption, its cards, and anything after them,
     * such as a seat's chips. Captions line up in one column.
     */
    private static void addTableRow(JPanel cards, int row, String caption,
                                    List<CardGraphic> graphics,
                                    java.awt.Component... after) {
        GridBagConstraints place = new GridBagConstraints();
        place.gridy = row;
        place.anchor = GridBagConstraints.WEST;
        place.insets = new Insets(0, 0, 0, 8);
        cards.add(new JLabel(caption), place);

        JPanel strip = new JPanel(new FlowLayout(FlowLayout.LEADING, 4, 2));
        for (CardGraphic graphic : graphics) {
            strip.add(graphic);
        }
        for (java.awt.Component component : after) {
            strip.add(Box.createHorizontalStrut(10));
            strip.add(component);
        }
        place.gridx = 1;
        place.weightx = 1;
        place.insets = new Insets(0, 0, 0, 0);
        cards.add(strip, place);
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

    private static JPanel row(java.awt.Component... components) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEADING, 5, 2));
        row.setAlignmentX(LEFT_ALIGNMENT);
        for (java.awt.Component component : components) {
            row.add(component);
        }
        return row;
    }

    private void receive(TableState next) {
        table = next;
        List<TableEventView> events = next.getEvents();
        if (!events.isEmpty() && TableEventView.BLIND.equals(events.get(0).getType())) {
            history.setText("");
            lastMoveSource = "";
        }
        if (TableState.DECIDED_BY_LLM.equals(next.getDecidedBy())) {
            lastMoveSource = "LLM";
        } else if (TableState.DECIDED_BY_BUILT_IN.equals(next.getDecidedBy())) {
            lastMoveSource = "Local";
        }
        for (TableEventView event : events) {
            history.append(event.getText() + "\n");
        }
        history.setCaretPosition(history.getDocument().getLength());
        feedback.setText(next.getErrorMessage().isEmpty() ? " " : next.getErrorMessage());
        if (next.getErrorMessage().isEmpty() && (next.canBet() || next.canRaise())) {
            amount.setText(Integer.toString(next.getMinWager()));
        }
        refresh();
    }

    /** Refreshes the selected provider's availability without blocking Play on a credential lookup. */
    public void refreshOpponentMode() {
        long request = ++modeRequest;
        configuredMode = "Checking…";
        showOpponentMode();
        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() {
                return opponent.isConfigured();
            }

            @Override
            protected void done() {
                if (request != modeRequest) {
                    return;
                }
                try {
                    configuredMode = get() ? "LLM" : "Local";
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    configuredMode = "Unknown";
                } catch (ExecutionException exception) {
                    configuredMode = "Unknown";
                }
                showOpponentMode();
            }
        }.execute();
    }

    private void showOpponentMode() {
        String lastMove = lastMoveSource.isEmpty() ? "" : "   ·   Last move: " + lastMoveSource;
        opponentMode.setText("Configured: " + configuredMode + lastMove);
    }

    private void refresh() {
        showOpponentMode();
        boolean dealt = table.getHandNumber() > 0;
        heading.setText(dealt ? "Hand " + table.getHandNumber() + "  ·  "
                        + table.getStreet() : "Heads-up poker");
        showCards(computerCards, table.getOpponentCards());
        showCards(yourCards, table.getHumanCards());
        showCards(boardCards, table.getBoardCards());
        otherSeat.setText(seat(table.getOpponentChips(), table.getOpponentBet()));
        yourSeat.setText(seat(table.getHumanChips(), table.getHumanBet()));
        int totalPot = table.getPot() + table.getHumanBet() + table.getOpponentBet();
        pot.setText(dealt ? "Pot:   " + totalPot : "Pot:   —");
        turn.setText(turnDescription());
        message.setText(table.getMessage().isEmpty() ? " " : table.getMessage());
        deal.setText(table.isMatchOver() ? "New Match" : "New Hand");
        deal.setEnabled(!busy && !table.isHandInProgress());
        boolean acting = !busy && table.isHandInProgress() && table.isHumanToAct();
        fold.setEnabled(acting && table.canFold());
        check.setEnabled(acting && table.canCheck());
        call.setEnabled(acting && table.canCall());
        call.setText(table.canCall() ? "Call " + table.getCallAmount() : "Call");
        bet.setEnabled(acting && table.canBet());
        raise.setEnabled(acting && table.canRaise());
        boolean canWager = bet.isEnabled() || raise.isEnabled();
        amount.setEnabled(canWager);
        low.setEnabled(canWager);
        allIn.setEnabled(canWager);
        String range = table.getMinWager() + "–" + table.getMaxWager();
        wagerLabel.setText(amount.isEnabled() ? "Round total (" + range + ")" : "Round total");
        retry.setVisible(!busy && table.isOpponentToAct() && !feedback.getText().isBlank());
    }

    private String turnDescription() {
        if (table.isMatchOver()) {
            return table.getHumanChips() > table.getOpponentChips()
                    ? "Match over — you win." : "Match over — computer wins.";
        }
        if (table.isHandOver()) {
            return "Hand complete";
        }
        if (table.isHumanToAct()) {
            return "Your turn";
        }
        if (table.isOpponentToAct()) {
            return busy ? "Computer is deciding…" : "Computer’s turn";
        }
        return "Choose New Hand to deal.";
    }

    private String seat(int stack, int committed) {
        if (table.getHandNumber() == 0) {
            return "—";
        }
        return "Stack: " + stack + "     In this round: " + committed;
    }

    /**
     * Shows the cards with the given picture ids in the graphics, in order: a
     * card back for {@link CardIds#BACK}, and an empty slot where there is no
     * card, such as community cards not dealt yet.
     */
    private static void showCards(List<CardGraphic> graphics, List<String> ids) {
        for (int i = 0; i < graphics.size(); i++) {
            if (i >= ids.size()) {
                graphics.get(i).showEmpty();
            } else if (CardIds.BACK.equals(ids.get(i))) {
                graphics.get(i).showFaceDown();
            } else {
                graphics.get(i).showCard(card(ids.get(i)));
            }
        }
    }

    private static String card(String id) {
        int end = id.length() - 1;
        return id.substring(0, end) + "♠♥♦♣".charAt("SHDC".indexOf(id.charAt(end)));
    }

    private void submitWager(String action) {
        try {
            int total = Integer.parseInt(amount.getText().trim());
            runAction(() -> player.execute(action, total));
        } catch (NumberFormatException exception) {
            feedback.setText("Enter a whole number of chips.");
            amount.requestFocusInWindow();
        }
    }

    // A single command owns the session until its presenter has finished publishing.
    private void runAction(Runnable command) {
        if (busy) {
            return;
        }
        busy = true;
        feedback.setText(" ");
        refresh();
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                command.run();
                return null;
            }

            @Override
            protected void done() {
                try {
                    get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    feedback.setText("The action was interrupted.");
                } catch (ExecutionException exception) {
                    feedback.setText("Could not complete the action: "
                            + exception.getCause().getMessage());
                }
                busy = false;
                refresh();
                if (table.isOpponentToAct() && feedback.getText().isBlank()) {
                    runAction(opponent::execute);
                }
            }
        }.execute();
    }
}
