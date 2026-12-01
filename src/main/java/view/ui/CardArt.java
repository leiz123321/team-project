package view.ui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Paints the faces of the playing cards small. A face is read from the
 * classpath by its id (rank and suit letter, such as "AS" or "10H", or
 * "back"), scaled down in steps to exactly the pixels it will cover, and
 * given round corners; the scaled faces are kept, so a card is only scaled
 * once for a size. Under each card lies a hairline of shadow.
 */
public final class CardArt {

    /** The height of a card divided by its width. */
    public static final double ASPECT = 1.4;

    private static final String DIRECTORY = "/cards/";
    private static final String EXTENSION = ".jpg";
    private static final double CORNER = 0.05;
    private static final double SHADOW_SPREAD = 1.2;
    private static final double SHADOW_DROP = 2.4;
    private static final double SHADOW_ALPHA = 0.34;
    private static final double EDGE_ALPHA = 0.45;
    private static final double PLACE_RIM = 0.34;
    private static final double PLACE_RIM_WARM = 0.85;
    private static final double PLACE_FILL = 0.025;
    private static final double PLACE_FILL_WARM = 0.06;
    private static final double PLACE_STROKE = 1.2;
    private static final int KEPT_FACES = 600;

    private static final Map<String, BufferedImage> SCALED = new LinkedHashMap<>(KEPT_FACES, 1f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
            return size() > KEPT_FACES;
        }
    };

    private CardArt() {
    }

    /**
     * Paints a card.
     *
     * @param canvas the painter
     * @param cardId the id of the face: rank and suit letter, or "back"
     * @param x the left edge
     * @param y the top edge
     * @param width the width; the height follows from {@link #ASPECT}
     * @param alpha how visible the card is, from 0 to 1
     */
    public static void paint(Canvas canvas, String cardId, double x, double y, double width, double alpha) {
        Point2D topLeft = canvas.toDevice(x, y);
        Point2D bottomRight = canvas.toDevice(x + width, y + width * ASPECT);
        int deviceX = (int) Math.round(topLeft.getX());
        int deviceY = (int) Math.round(topLeft.getY());
        int deviceWidth = Math.max(1, (int) Math.round(bottomRight.getX() - topLeft.getX()));
        int deviceHeight = Math.max(1, (int) Math.round(bottomRight.getY() - topLeft.getY()));
        BufferedImage face = face(cardId, deviceWidth, deviceHeight);
        if (face == null) {
            paintPlace(canvas, x, y, width, 0.0, alpha);
        }
        else {
            canvas.withAlpha(alpha, () -> {
                paintShadow(canvas, x, y, width);
                Graphics2D graphics = canvas.graphics();
                AffineTransform transform = graphics.getTransform();
                graphics.setTransform(new AffineTransform());
                graphics.drawImage(face, deviceX, deviceY, null);
                graphics.setTransform(transform);
            });
        }
    }

    /**
     * Paints the place where a card can go: the outline of a card and
     * nothing in it.
     *
     * @param canvas the painter
     * @param x the left edge
     * @param y the top edge
     * @param width the width; the height follows from {@link #ASPECT}
     * @param warmth how bright the outline is, from 0 (at rest) to 1 (the
     *        pointer is over it)
     * @param alpha how visible the place is, from 0 to 1
     */
    public static void paintPlace(Canvas canvas, double x, double y, double width, double warmth, double alpha) {
        RoundRectangle2D outline = outline(x, y, width, 0.0);
        canvas.fill(outline, Palette.alpha(Palette.IVORY, (PLACE_FILL + (PLACE_FILL_WARM - PLACE_FILL) * warmth)
                * alpha));
        canvas.outline(outline, Palette.alpha(Palette.GOLD, (PLACE_RIM + (PLACE_RIM_WARM - PLACE_RIM) * warmth)
                * alpha), PLACE_STROKE);
    }

    /**
     * Returns the outline of a card: a rectangle with round corners.
     *
     * @param x the left edge of the card
     * @param y the top edge of the card
     * @param width the width of the card
     * @param grow how far outside the card the outline runs
     * @return the outline, in design units
     */
    public static RoundRectangle2D outline(double x, double y, double width, double grow) {
        double corner = 2.0 * (width * CORNER + grow);
        return new RoundRectangle2D.Double(x - grow, y - grow, width + 2.0 * grow, width * ASPECT + 2.0 * grow,
                corner, corner);
    }

    /** A hairline of shadow: a dark edge all round, a little heavier underneath. */
    private static void paintShadow(Canvas canvas, double x, double y, double width) {
        double pixel = canvas.devicePixel();
        RoundRectangle2D soft = outline(x, y, width, SHADOW_SPREAD);
        soft.setFrame(soft.getX(), soft.getY(), soft.getWidth(), soft.getHeight() + SHADOW_DROP);
        canvas.fill(soft, Palette.alpha(Color.BLACK, SHADOW_ALPHA));
        canvas.fill(outline(x, y, width, pixel), Palette.alpha(Color.BLACK, EDGE_ALPHA));
    }

    /** Returns the face scaled to a size in device pixels, with round corners, or null if there is none. */
    private static BufferedImage face(String cardId, int width, int height) {
        String key = cardId + '@' + width + 'x' + height;
        BufferedImage face;
        synchronized (SCALED) {
            face = SCALED.get(key);
        }
        if (face == null) {
            BufferedImage original = Pictures.load(DIRECTORY + cardId + EXTENSION);
            if (original != null) {
                face = rounded(Pictures.scaled(original, width, height));
                synchronized (SCALED) {
                    SCALED.put(key, face);
                }
            }
        }
        return face;
    }

    /** Cuts the corners of a face round, with a soft edge. */
    private static BufferedImage rounded(BufferedImage face) {
        int width = face.getWidth();
        int height = face.getHeight();
        BufferedImage cut = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = cut.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setColor(Color.WHITE);
        double corner = 2.0 * width * CORNER;
        graphics.fill(new RoundRectangle2D.Double(0.0, 0.0, width, height, corner, corner));
        graphics.setComposite(AlphaComposite.SrcIn);
        graphics.drawImage(face, 0, 0, null);
        graphics.dispose();
        return cut;
    }
}
