package view.ui;

import java.awt.Color;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;

/**
 * A quiet line that says which keys do what: the name of each key in small
 * gold capitals, then what it does in italics. Arrow keys are drawn as small
 * arrows, so that they look the same whatever glyphs a font has.
 */
public final class KeyHints {

    /** The mark for the up arrow key inside the name of a key. */
    public static final char UP = '↑';

    /** The mark for the down arrow key inside the name of a key. */
    public static final char DOWN = '↓';

    /** The mark for the left arrow key inside the name of a key. */
    public static final char LEFT = '←';

    /** The mark for the right arrow key inside the name of a key. */
    public static final char RIGHT = '→';

    private static final double KEY_ALPHA = 0.78;
    private static final double MEANING_ALPHA = 0.42;
    private static final double KEY_GAP = 12.0;
    private static final double PAIR_GAP = 44.0;
    private static final double SPACE_WIDTH = 9.0;
    private static final double ARROW_LENGTH = 15.0;
    private static final double ARROW_HEAD = 4.2;
    private static final double UPRIGHT_ARROW_WIDTH = 13.0;
    private static final double LEVEL_ARROW_WIDTH = 19.0;
    private static final double ARROW_RISE = 5.5;
    private static final double ARROW_STROKE = 1.3;
    private static final double QUARTER_TURN = Math.PI / 2.0;

    private KeyHints() {
    }

    /**
     * Paints a line of hints, starting at a point and running to the right.
     *
     * @param canvas the painter
     * @param x where the line starts
     * @param y the baseline
     * @param alpha the opacity of the whole line, from 0 to 1
     * @param pairs the hints: the name of a key, then what it does, and so on
     */
    public static void paint(Canvas canvas, double x, double y, double alpha, String... pairs) {
        double pen = x;
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            pen = paintKey(canvas, pairs[i], pen, y, Palette.alpha(Palette.GOLD, KEY_ALPHA * alpha));
            pen += KEY_GAP;
            pen += canvas.text(pairs[i + 1], Type.HINT, Palette.alpha(Palette.IVORY, MEANING_ALPHA * alpha), pen, y,
                    Canvas.LEFT);
            pen += PAIR_GAP;
        }
    }

    /**
     * Returns how wide a line of hints is, so that it can be centred.
     *
     * @param pairs the hints: the name of a key, then what it does, and so on
     * @return the width in design units, from the first key to the end of
     *         the last meaning
     */
    public static double width(String... pairs) {
        double width = 0.0;
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (i > 0) {
                width += PAIR_GAP;
            }
            width += keyWidth(pairs[i]) + KEY_GAP + Type.width(pairs[i + 1], Type.HINT);
        }
        return width;
    }

    /** Returns the width of the name of a key as {@link #paintKey} sets it. */
    private static double keyWidth(String key) {
        double width = 0.0;
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < key.length(); i++) {
            char letter = key.charAt(i);
            if (isArrow(letter) || letter == ' ') {
                width += Type.width(word.toString(), Type.HINT_KEY);
                word.setLength(0);
                if (letter == ' ') {
                    width += SPACE_WIDTH;
                }
                else if (letter == LEFT || letter == RIGHT) {
                    width += LEVEL_ARROW_WIDTH;
                }
                else {
                    width += UPRIGHT_ARROW_WIDTH;
                }
            }
            else {
                word.append(letter);
            }
        }
        return width + Type.width(word.toString(), Type.HINT_KEY);
    }

    /** Sets the name of a key, drawing its arrow marks, and returns where the pen is afterwards. */
    private static double paintKey(Canvas canvas, String key, double x, double y, Color color) {
        double pen = x;
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < key.length(); i++) {
            char letter = key.charAt(i);
            if (isArrow(letter) || letter == ' ') {
                pen = flush(canvas, word, pen, y, color);
                if (letter == ' ') {
                    pen += SPACE_WIDTH;
                }
                else {
                    double width = UPRIGHT_ARROW_WIDTH;
                    if (letter == LEFT || letter == RIGHT) {
                        width = LEVEL_ARROW_WIDTH;
                    }
                    paintArrow(canvas, letter, pen + width / 2.0, y - ARROW_RISE, color);
                    pen += width;
                }
            }
            else {
                word.append(letter);
            }
        }
        return flush(canvas, word, pen, y, color);
    }

    private static double flush(Canvas canvas, StringBuilder word, double x, double y, Color color) {
        double pen = x;
        if (word.length() > 0) {
            pen += canvas.text(word.toString(), Type.HINT_KEY, color, x, y, Canvas.LEFT);
            word.setLength(0);
        }
        return pen;
    }

    private static boolean isArrow(char letter) {
        return letter == UP || letter == DOWN || letter == LEFT || letter == RIGHT;
    }

    /** Draws a small arrow: a shaft with an open head, pointing the way the key moves things. */
    private static void paintArrow(Canvas canvas, char arrow, double centreX, double centreY, Color color) {
        double turn = 0.0;
        if (arrow == RIGHT) {
            turn = QUARTER_TURN;
        }
        else if (arrow == DOWN) {
            turn = 2.0 * QUARTER_TURN;
        }
        else if (arrow == LEFT) {
            turn = -QUARTER_TURN;
        }
        double half = ARROW_LENGTH / 2.0;
        Path2D shape = new Path2D.Double();
        shape.moveTo(0.0, half);
        shape.lineTo(0.0, -half);
        shape.moveTo(-ARROW_HEAD, -half + ARROW_HEAD);
        shape.lineTo(0.0, -half);
        shape.lineTo(ARROW_HEAD, -half + ARROW_HEAD);
        AffineTransform placement = new AffineTransform();
        placement.translate(centreX, centreY);
        placement.rotate(turn);
        canvas.outline(placement.createTransformedShape(shape), color, ARROW_STROKE);
    }
}
