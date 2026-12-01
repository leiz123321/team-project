package view.ui;

import java.awt.Color;

/**
 * The colours of the game, taken from the deck: ivory type on a near-black
 * ground, old gold for labels and hairlines, and wine as a rare accent.
 */
public final class Palette {

    /** The colour of type. */
    public static final Color IVORY = new Color(0xF3, 0xEB, 0xDD);

    /** The colour of labels in small capitals and of hairline rules. */
    public static final Color GOLD = new Color(0xB9, 0x98, 0x5C);

    /** The accent, used sparingly. */
    public static final Color WINE = new Color(0x8C, 0x2F, 0x45);

    /** Wine lifted towards ivory, so that a sentence tinted with it can still be read on the dark ground. */
    public static final Color ROSE = new Color(0xD9, 0x8C, 0x9B);

    /** The colour type warms to when the pointer is over a control. */
    public static final Color WARM_WHITE = new Color(0xFF, 0xF4, 0xDC);

    /** The near-black ground. */
    public static final Color GROUND = new Color(0x04, 0x07, 0x06);

    /** The body of the diamond that rides on a rail. */
    public static final Color THUMB = new Color(0xE4, 0xC4, 0x86);

    /** The dark heart of the diamond that rides on a rail. */
    public static final Color THUMB_CORE = new Color(0x1A, 0x14, 0x0A);

    /** How much of its strength a disabled control keeps. */
    public static final double DISABLED_STRENGTH = 0.32;

    static final int OPAQUE = 255;

    private Palette() {
    }

    /**
     * Returns a colour with its opacity replaced.
     *
     * @param color the colour
     * @param alpha the opacity, from 0 (invisible) to 1 (opaque); values
     *        outside that range are brought into it
     * @return the same hue at that opacity
     */
    public static Color alpha(Color color, double alpha) {
        double clamped = Math.max(0.0, Math.min(1.0, alpha));
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), (int) Math.round(OPAQUE * clamped));
    }

    /**
     * Returns the colour that lies between two colours.
     *
     * @param from the colour at 0
     * @param to the colour at 1
     * @param amount how far to go from the first to the second, from 0 to 1
     * @return the blend, opaque
     */
    public static Color mix(Color from, Color to, double amount) {
        double t = Math.max(0.0, Math.min(1.0, amount));
        return new Color(
                channel(from.getRed(), to.getRed(), t),
                channel(from.getGreen(), to.getGreen(), t),
                channel(from.getBlue(), to.getBlue(), t));
    }

    private static int channel(int from, int to, double amount) {
        return (int) Math.round(from + (to - from) * amount);
    }
}
