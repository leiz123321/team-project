package view.ui;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The typography of the game in one place: every kind of text the screens set
 * has its font here, at its size in design units and with its letter-spacing.
 * Labels are letter-spaced capitals, prose is italic, and numbers use the
 * cuts with lining figures.
 */
public final class Type {

    /** The name of the game on the main menu. */
    public static final Font TITLE = font(Face.MEDIUM, 132, 0.16);

    /** The name of a screen, at its top. */
    public static final Font SCREEN_TITLE = font(Face.MEDIUM, 64, 0.16);

    /** The line under the name of the game. */
    public static final Font STRAPLINE = font(Face.MEDIUM_ITALIC, 34, 0.01);

    /** The line under the name of a screen. */
    public static final Font SCREEN_STRAPLINE = font(Face.MEDIUM_ITALIC, 26, 0.01);

    /** An item of the main menu. */
    public static final Font ITEM = font(Face.SEMIBOLD, 40, 0.2);

    /** An item of a choice inside a screen. */
    public static final Font CHOICE = font(Face.SEMIBOLD, 32, 0.2);

    /** The remark beside an item of the main menu. */
    public static final Font NOTE = font(Face.MEDIUM_ITALIC, 24, 0.01);

    /** The remark beside an item of a choice inside a screen. */
    public static final Font CHOICE_NOTE = font(Face.MEDIUM_ITALIC, 23, 0.01);

    /** A small label in capitals. */
    public static final Font LABEL = font(Face.SEMIBOLD, 17, 0.22);

    /** A small label in capitals that contains numbers. */
    public static final Font LABEL_LINING = font(Face.LINING_SEMIBOLD, 17, 0.22);

    /** A large amount. */
    public static final Font FIGURE_LARGE = font(Face.LINING_MEDIUM, 64, 0.02);

    /** An amount of middle size. */
    public static final Font FIGURE_MEDIUM = font(Face.LINING_MEDIUM, 50, 0.02);

    /** An amount beside its label. */
    public static final Font FIGURE = font(Face.LINING_MEDIUM, 38, 0.02);

    /** An amount in a line of a list. */
    public static final Font FIGURE_SMALL = font(Face.LINING_MEDIUM, 26, 0.02);

    /** A date or another long row of figures in a list. */
    public static final Font FIGURE_TEXT = font(Face.LINING_MEDIUM, 23, 0.03);

    /** The amounts at the two ends of a rail. */
    public static final Font FIGURE_TINY = font(Face.LINING_MEDIUM, 20, 0.04);

    /** A sentence about what just happened. */
    public static final Font CAPTION = font(Face.MEDIUM_ITALIC, 30, 0.01);

    /** A sentence of smaller weight: a description, a status, a message. */
    public static final Font REMARK = font(Face.MEDIUM_ITALIC, 25, 0.01);

    /** Running prose, such as the story of a hand. */
    public static final Font PROSE = font(Face.MEDIUM_ITALIC, 22, 0.01);

    /** The word on a plaque. */
    public static final Font PLAQUE = font(Face.LINING_SEMIBOLD, 25, 0.2);

    /** The key under a plaque. */
    public static final Font PLAQUE_KEY = font(Face.MEDIUM_ITALIC, 16, 0.05);

    /** What a key does, in a line of key hints. */
    public static final Font HINT = font(Face.MEDIUM_ITALIC, 20, 0.02);

    /** The name of a key, in a line of key hints. */
    public static final Font HINT_KEY = font(Face.LINING_SEMIBOLD, 14, 0.2);

    /** The line at the top of the game screen: where the user is. */
    public static final Font TOP_LINE = font(Face.SEMIBOLD, 18, 0.24);

    /** The parts of the line at the top of the game screen that contain numbers. */
    public static final Font TOP_LINE_LINING = font(Face.LINING_SEMIBOLD, 18, 0.24);

    /** The name of a poker hand, in capitals. */
    public static final Font HAND_NAME = font(Face.SEMIBOLD, 19, 0.22);

    /** A chance, as a percentage. */
    public static final Font PERCENT = font(Face.LINING_MEDIUM, 30, 0.02);

    /** A few quiet words beside a figure. */
    public static final Font ASIDE = font(Face.MEDIUM_ITALIC, 18, 0.02);

    /** How a hand or a match came out. */
    public static final Font RESULT = font(Face.MEDIUM_ITALIC, 40, 0.01);

    /** The label over the amount of a bet or a raise. */
    public static final Font AMOUNT_LABEL = font(Face.SEMIBOLD, 18, 0.26);

    /** How text is measured: antialiased, with fractional metrics, at any scale. */
    private static final FontRenderContext MEASURE = new FontRenderContext(null, true, true);

    private static final Font FALLBACK = new Font(Font.SERIF, Font.PLAIN, 1);
    private static final String WORD_GAP = "\\s+";
    private static final String SPACE = " ";

    private Type() {
    }

    /**
     * Returns a cut at a size and with a letter-spacing.
     *
     * @param face the cut
     * @param size the size in design units
     * @param tracking the space added after every letter, as a fraction of
     *        the size
     * @return the font
     */
    public static Font font(Face face, double size, double tracking) {
        Map<TextAttribute, Object> attributes = new HashMap<>();
        attributes.put(TextAttribute.TRACKING, (float) tracking);
        attributes.put(TextAttribute.KERNING, TextAttribute.KERNING_ON);
        return face.base().deriveFont((float) size).deriveFont(attributes);
    }

    /**
     * Returns a font at another size, with the same cut and letter-spacing.
     *
     * @param font the font
     * @param size the new size in design units
     * @return the resized font
     */
    public static Font resized(Font font, double size) {
        return font.deriveFont((float) size);
    }

    /**
     * Returns the space that the letter-spacing of a font adds after each
     * letter, in the units of its size. The last letter of a line carries it
     * too, so text that is centred or set flush right is moved back by it.
     *
     * @param font the font
     * @return the added space, 0 for a font without letter-spacing
     */
    public static double trackingOf(Font font) {
        Object tracking = font.getAttributes().get(TextAttribute.TRACKING);
        double space = 0.0;
        if (tracking instanceof Number) {
            space = ((Number) tracking).doubleValue() * font.getSize2D();
        }
        return space;
    }

    /**
     * Returns how wide a text is when set in a font, without the
     * letter-spacing after its last letter.
     *
     * @param text the text
     * @param font the font
     * @return the width in the units of the font's size; 0 for an empty text
     */
    public static double width(String text, Font font) {
        double width = 0.0;
        if (!text.isEmpty()) {
            width = layout(text, font, MEASURE).getAdvance() - trackingOf(font);
        }
        return width;
    }

    /**
     * Lays out one line of text. A character the font has no glyph for, such
     * as a suit symbol, is set in the platform's serif face at the same size,
     * so that nothing is ever shown as an empty box.
     *
     * @param text the text; must not be empty
     * @param font the font
     * @param context how the text will be rendered
     * @return the line, ready to be drawn or measured
     */
    public static TextLayout layout(String text, Font font, FontRenderContext context) {
        TextLayout layout;
        if (font.canDisplayUpTo(text) < 0) {
            layout = new TextLayout(text, font, context);
        }
        else {
            AttributedString string = new AttributedString(text);
            string.addAttribute(TextAttribute.FONT, font);
            Font fallback = FALLBACK.deriveFont(font.getSize2D());
            for (int i = 0; i < text.length(); i++) {
                if (!font.canDisplay(text.charAt(i))) {
                    string.addAttribute(TextAttribute.FONT, fallback, i, i + 1);
                }
            }
            layout = new TextLayout(string.getIterator(), context);
        }
        return layout;
    }

    /**
     * Breaks a text into lines that are no wider than a given width, at the
     * spaces between words. A single word that is wider than the width gets
     * a line of its own.
     *
     * @param text the text
     * @param font the font it will be set in
     * @param maxWidth the widest a line may be, in the units of the font's size
     * @return the lines, in order; empty for a blank text
     */
    public static List<String> wrap(String text, Font font, double maxWidth) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.trim().split(WORD_GAP)) {
            String candidate = word;
            if (line.length() > 0) {
                candidate = line + SPACE + word;
            }
            if (line.length() > 0 && width(candidate, font) > maxWidth) {
                lines.add(line.toString());
                line = new StringBuilder(word);
            }
            else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        return lines;
    }
}
