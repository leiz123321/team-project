package view;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;

import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleRole;
import javax.swing.JComponent;

/**
 * One playing card, drawn in code: face up with its rank and suit, face down
 * with a patterned back, or an empty slot shown as a dashed outline. Hearts
 * and diamonds are drawn in red, spades and clubs in black.
 *
 * <p>A card is given as text, the rank symbol followed by the suit symbol,
 * for example "A♠" or "10♥", the same way the presenters write cards.
 */
public class CardGraphic extends JComponent {

    /** The width of a card at its usual size, in pixels. */
    public static final int CARD_WIDTH = 40;

    /** The height of a card at its usual size, in pixels. */
    public static final int CARD_HEIGHT = 56;

    static final Color FACE = Color.WHITE;
    static final Color RED = new Color(0xC6, 0x28, 0x28);
    static final Color BLACK = new Color(0x21, 0x21, 0x21);
    static final Color BACK = new Color(0x2A, 0x4D, 0x8F);

    private static final Color EDGE = new Color(0x8A, 0x8A, 0x8A);
    private static final Color EMPTY_EDGE = new Color(0xAA, 0xAA, 0xAA);
    private static final Color BACK_PATTERN = new Color(0x4A, 0x6D, 0xAF);
    private static final float CORNER_ARC = 8f;
    private static final float[] DASHES = {4f, 3f};
    private static final int INDEX_LEFT = 4;
    private static final int PATTERN_GAP = 6;
    private static final int BACK_INSET = 3;
    private static final float RANK_SIZE = 12f;
    private static final float SMALL_SUIT_SIZE = 10f;
    private static final float BIG_SUIT_SIZE = 22f;

    private String card = "";
    private boolean faceDown;

    /**
     * Creates an empty slot at the usual card size.
     */
    public CardGraphic() {
        Dimension size = new Dimension(CARD_WIDTH, CARD_HEIGHT);
        setPreferredSize(size);
        setMinimumSize(size);
        setMaximumSize(size);
        setOpaque(false);
        // Dialog is Java's own font name and always has the four suit symbols.
        setFont(new Font(Font.DIALOG, Font.PLAIN, 12));
    }

    /**
     * Shows a card face up.
     *
     * @param text the card, for example "A♠"; null or an empty text shows an
     *        empty slot
     */
    public void showCard(String text) {
        this.card = text == null ? "" : text;
        this.faceDown = false;
        describe(this.card.isEmpty() ? "No card" : this.card);
    }

    /** Shows an empty slot. */
    public void showEmpty() {
        showCard("");
    }

    /** Shows the back of a card. */
    public void showFaceDown() {
        this.card = "";
        this.faceDown = true;
        describe("Face-down card");
    }

    /**
     * Returns the card shown face up, or an empty text for an empty slot or a
     * face-down card.
     */
    public String getCard() {
        return this.card;
    }

    /** Returns true if the back of a card is shown. */
    public boolean isFaceDown() {
        return this.faceDown;
    }

    private void describe(String description) {
        setToolTipText(description);
        getAccessibleContext().setAccessibleName(description);
        repaint();
    }

    /**
     * Describes the card to screen readers as a label whose name is the card,
     * for example "A♠". A plain component has no such description.
     */
    @Override
    public AccessibleContext getAccessibleContext() {
        if (this.accessibleContext == null) {
            this.accessibleContext = new AccessibleJComponent() {
                @Override
                public AccessibleRole getAccessibleRole() {
                    return AccessibleRole.LABEL;
                }
            };
        }
        return this.accessibleContext;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Shape outline = new RoundRectangle2D.Float(0.5f, 0.5f,
                    getWidth() - 1f, getHeight() - 1f,
                    CORNER_ARC, CORNER_ARC);
            if (this.faceDown) {
                paintBack(g, outline);
            } else if (this.card.isEmpty()) {
                g.setColor(EMPTY_EDGE);
                g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT,
                        BasicStroke.JOIN_ROUND, 10f, DASHES, 0f));
                g.draw(outline);
            } else {
                paintFace(g, outline);
            }
        } finally {
            g.dispose();
        }
    }

    private void paintBack(Graphics2D g, Shape outline) {
        g.setColor(BACK);
        g.fill(outline);
        Graphics2D pattern = (Graphics2D) g.create();
        pattern.clip(new RoundRectangle2D.Float(BACK_INSET, BACK_INSET,
                getWidth() - 2f * BACK_INSET, getHeight() - 2f * BACK_INSET,
                CORNER_ARC / 2, CORNER_ARC / 2));
        pattern.setColor(BACK_PATTERN);
        for (int x = -getHeight(); x < getWidth(); x += PATTERN_GAP) {
            pattern.drawLine(x, 0, x + getHeight(), getHeight());
            pattern.drawLine(x + getHeight(), 0, x, getHeight());
        }
        pattern.dispose();
        g.setColor(EDGE);
        g.draw(outline);
    }

    private void paintFace(Graphics2D g, Shape outline) {
        g.setColor(FACE);
        g.fill(outline);
        g.setColor(EDGE);
        g.draw(outline);

        int last = this.card.length() - 1;
        String rank = this.card.substring(0, last);
        String suit = this.card.substring(last);
        g.setColor(isRed(suit) ? RED : BLACK);
        paintIndex(g, rank, suit);
        // The same index, turned upside down, in the opposite corner.
        Graphics2D turned = (Graphics2D) g.create();
        turned.rotate(Math.PI, getWidth() / 2.0, getHeight() / 2.0);
        paintIndex(turned, rank, suit);
        turned.dispose();

        Font big = getFont().deriveFont(Font.PLAIN, BIG_SUIT_SIZE);
        g.setFont(big);
        FontMetrics metrics = g.getFontMetrics();
        int x = (getWidth() - metrics.stringWidth(suit)) / 2;
        int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
        g.drawString(suit, x, y);
    }

    private void paintIndex(Graphics2D g, String rank, String suit) {
        Font rankFont = getFont().deriveFont(Font.BOLD, RANK_SIZE);
        g.setFont(rankFont);
        int rankBaseline = g.getFontMetrics().getAscent();
        g.drawString(rank, INDEX_LEFT, rankBaseline);
        Font suitFont = getFont().deriveFont(Font.PLAIN, SMALL_SUIT_SIZE);
        g.setFont(suitFont);
        g.drawString(suit, INDEX_LEFT, rankBaseline + g.getFontMetrics().getAscent());
    }

    private static boolean isRed(String suit) {
        return "♥".equals(suit) || "♦".equals(suit);
    }
}
