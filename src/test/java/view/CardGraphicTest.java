package view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.accessibility.AccessibleRole;

import org.junit.jupiter.api.Test;

class CardGraphicTest {

    @Test
    void startsAsAnEmptySlotTheSizeOfACard() {
        CardGraphic graphic = new CardGraphic();

        assertEquals("", graphic.getCard());
        assertFalse(graphic.isFaceDown());
        assertEquals(new Dimension(CardGraphic.CARD_WIDTH, CardGraphic.CARD_HEIGHT), graphic.getPreferredSize());
        assertEquals(graphic.getPreferredSize(), graphic.getMaximumSize());
    }

    @Test
    void namesTheCardItShowsForTooltipsAndScreenReaders() {
        CardGraphic graphic = new CardGraphic();

        graphic.showCard("10♥");

        assertEquals("10♥", graphic.getCard());
        assertEquals("10♥", graphic.getToolTipText());
        assertEquals("10♥", graphic.getAccessibleContext().getAccessibleName());
        assertEquals(AccessibleRole.LABEL, graphic.getAccessibleContext().getAccessibleRole());
    }

    @Test
    void canShowTheBackOfACardAndThenAFaceOrAnEmptySlotAgain() {
        CardGraphic graphic = new CardGraphic();

        graphic.showFaceDown();
        assertTrue(graphic.isFaceDown());
        assertEquals("", graphic.getCard());
        assertEquals("Face-down card", graphic.getToolTipText());

        graphic.showCard("A♠");
        assertFalse(graphic.isFaceDown());

        graphic.showEmpty();
        assertEquals("", graphic.getCard());
        assertEquals("No card", graphic.getToolTipText());

        graphic.showCard(null);
        assertEquals("", graphic.getCard());
    }

    @Test
    void drawsHeartsAndDiamondsInRedOnAWhiteFace() {
        for (String card : new String[] {"Q♥", "10♦"}) {
            BufferedImage image = draw(card);

            assertTrue(count(image, CardGraphic.RED) > 20, card + " has red ink");
            assertTrue(count(image, CardGraphic.FACE) > pixels(image) / 2, card + " has a white face");
        }
    }

    @Test
    void drawsSpadesAndClubsInBlackWithNoRed() {
        for (String card : new String[] {"A♠", "7♣"}) {
            BufferedImage image = draw(card);

            assertEquals(0, count(image, CardGraphic.RED), card + " has no red ink");
            assertTrue(count(image, CardGraphic.BLACK) > 20, card + " has black ink");
        }
    }

    @Test
    void drawsTheBackOfACardInBlue() {
        CardGraphic graphic = new CardGraphic();
        graphic.showFaceDown();

        BufferedImage image = draw(graphic);

        assertTrue(count(image, CardGraphic.BACK) > pixels(image) / 4);
        assertEquals(0, count(image, CardGraphic.FACE));
    }

    @Test
    void leavesTheMiddleOfAnEmptySlotSeeThrough() {
        BufferedImage image = draw(new CardGraphic());

        int middle = image.getRGB(CardGraphic.CARD_WIDTH / 2, CardGraphic.CARD_HEIGHT / 2);
        assertEquals(0, middle >>> 24, "fully transparent");
        assertEquals(0, count(image, CardGraphic.FACE));
    }

    private static BufferedImage draw(String card) {
        CardGraphic graphic = new CardGraphic();
        graphic.showCard(card);
        return draw(graphic);
    }

    private static BufferedImage draw(CardGraphic graphic) {
        graphic.setSize(CardGraphic.CARD_WIDTH, CardGraphic.CARD_HEIGHT);
        BufferedImage image = new BufferedImage(CardGraphic.CARD_WIDTH, CardGraphic.CARD_HEIGHT,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        graphic.paint(g);
        g.dispose();
        return image;
    }

    /** Counts the fully opaque pixels of exactly the given colour. */
    private static int count(BufferedImage image, Color color) {
        int wanted = color.getRGB();
        int found = 0;
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                if (image.getRGB(x, y) == wanted) {
                    found++;
                }
            }
        }
        return found;
    }

    private static int pixels(BufferedImage image) {
        return image.getWidth() * image.getHeight();
    }
}
