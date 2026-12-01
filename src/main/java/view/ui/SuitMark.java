package view.ui;

import java.awt.Color;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/**
 * The four suit marks, drawn as shapes. The typeface of the game has no suit
 * symbols, so wherever a suit has to be shown small, it is drawn.
 */
public final class SuitMark {

    /** The letter of spades in a card id. */
    public static final char SPADES = 'S';

    /** The letter of hearts in a card id. */
    public static final char HEARTS = 'H';

    /** The letter of diamonds in a card id. */
    public static final char DIAMONDS = 'D';

    /** The letter of clubs in a card id. */
    public static final char CLUBS = 'C';

    /** The outline of a heart that fills the square from -1 to 1: a start point, then cubic curves. */
    private static final double[] HEART_START = {0.0, 0.95};
    private static final double[][] HEART_CURVES = {
        {-0.85, 0.35, -1.0, -0.15, -1.0, -0.4},
        {-1.0, -0.75, -0.76, -0.95, -0.5, -0.95},
        {-0.26, -0.95, -0.06, -0.8, 0.0, -0.55},
        {0.06, -0.8, 0.26, -0.95, 0.5, -0.95},
        {0.76, -0.95, 1.0, -0.75, 1.0, -0.4},
        {1.0, -0.15, 0.85, 0.35, 0.0, 0.95},
    };

    /** The outline of a diamond with slightly hollow sides: a start point, then quadratic curves. */
    private static final double[] DIAMOND_START = {0.0, -1.0};
    private static final double[][] DIAMOND_CURVES = {
        {0.34, -0.42, 0.78, 0.0},
        {0.34, 0.42, 0.0, 1.0},
        {-0.34, 0.42, -0.78, 0.0},
        {-0.34, -0.42, 0.0, -1.0},
    };

    /** The discs of a club, each as left, top, and diameter; the last one fills the gap between the others. */
    private static final double[][] CLUB_DISCS = {
        {-0.44, -1.0, 0.88},
        {-1.0, -0.3, 0.88},
        {0.12, -0.3, 0.88},
        {-0.3, -0.35, 0.6},
    };

    /** How a heart is turned on its head and squeezed to make the body of a spade. */
    private static final double SPADE_SHIFT = -0.2;
    private static final double SPADE_SQUEEZE = -0.8;
    private static final double SPADE_FOOT_TOP = 0.1;
    private static final double CLUB_FOOT_TOP = 0.0;

    /** The foot of a spade or a club: where its stem bends and how wide it stands. */
    private static final double FOOT_BEND_X = 0.05;
    private static final double FOOT_BEND_Y = 0.75;
    private static final double FOOT_HALF_WIDTH = 0.42;

    private static final Shape HEART = heart();
    private static final Shape SPADE = spade();
    private static final Shape DIAMOND = diamond();
    private static final Shape CLUB = club();

    private SuitMark() {
    }

    /**
     * Returns whether a suit is one of the two red ones.
     *
     * @param suit the letter of the suit in a card id
     * @return true for hearts and diamonds
     */
    public static boolean isRed(char suit) {
        return suit == HEARTS || suit == DIAMONDS;
    }

    /**
     * Paints a suit mark.
     *
     * @param canvas the painter
     * @param suit the letter of the suit in a card id: S, H, D, or C
     * @param centreX the centre of the mark, horizontally
     * @param centreY the centre of the mark, vertically
     * @param size the height of the mark
     * @param color the colour, with its opacity
     */
    public static void paint(Canvas canvas, char suit, double centreX, double centreY, double size, Color color) {
        Shape unit = CLUB;
        if (suit == SPADES) {
            unit = SPADE;
        }
        else if (suit == HEARTS) {
            unit = HEART;
        }
        else if (suit == DIAMONDS) {
            unit = DIAMOND;
        }
        AffineTransform placement = new AffineTransform();
        placement.translate(centreX, centreY);
        placement.scale(size / 2.0, size / 2.0);
        canvas.fill(placement.createTransformedShape(unit), color);
    }

    private static Shape heart() {
        Path2D path = new Path2D.Double();
        path.moveTo(HEART_START[0], HEART_START[1]);
        for (double[] curve : HEART_CURVES) {
            int i = 0;
            path.curveTo(curve[i++], curve[i++], curve[i++], curve[i++], curve[i++], curve[i]);
        }
        path.closePath();
        return path;
    }

    /** A spade: a heart turned on its head, on a foot. */
    private static Shape spade() {
        AffineTransform flip = new AffineTransform();
        flip.translate(0.0, SPADE_SHIFT);
        flip.scale(1.0, SPADE_SQUEEZE);
        Area area = new Area(flip.createTransformedShape(heart()));
        area.add(new Area(foot(SPADE_FOOT_TOP)));
        return area;
    }

    private static Shape diamond() {
        Path2D path = new Path2D.Double();
        path.moveTo(DIAMOND_START[0], DIAMOND_START[1]);
        for (double[] curve : DIAMOND_CURVES) {
            int i = 0;
            path.quadTo(curve[i++], curve[i++], curve[i++], curve[i]);
        }
        path.closePath();
        return path;
    }

    /** A club: three discs on a foot. */
    private static Shape club() {
        Area area = new Area(foot(CLUB_FOOT_TOP));
        for (double[] disc : CLUB_DISCS) {
            area.add(new Area(new Ellipse2D.Double(disc[0], disc[1], disc[2], disc[2])));
        }
        return area;
    }

    /** The foot of a spade or a club: a stem that widens downwards. */
    private static Shape foot(double top) {
        Path2D path = new Path2D.Double();
        path.moveTo(0.0, top);
        path.quadTo(-FOOT_BEND_X, FOOT_BEND_Y, -FOOT_HALF_WIDTH, 1.0);
        path.lineTo(FOOT_HALF_WIDTH, 1.0);
        path.quadTo(FOOT_BEND_X, FOOT_BEND_Y, 0.0, top);
        path.closePath();
        return path;
    }
}
