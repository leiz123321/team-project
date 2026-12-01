package view.ui;

/**
 * The top of every screen but the main menu, set the way the menu sets the
 * name of the game, at a smaller size: the name of the screen in wide
 * capitals, a gold hairline under it, and a line in gold italics.
 */
public final class Heading {

    /** Where the heading, and the content under it, starts on the left. */
    public static final double LEFT = 146.0;

    /** Where text that is indented under the heading starts, as the items of the main menu are. */
    public static final double INDENT = 178.0;

    /** The baseline of the line of key hints at the bottom of a screen. */
    public static final double HINTS_BASELINE = 1026.0;

    /** Where the line of key hints starts. */
    public static final double HINTS_LEFT = 156.0;

    /** The height at which the plaques at the bottom of a screen are centred. */
    public static final double PLAQUE_LINE = 1012.0;

    private static final double TITLE_BASELINE = 164.0;
    private static final double TITLE_ALPHA = 0.97;
    private static final double RULE_LEFT = 150.0;
    private static final double RULE_RIGHT = 640.0;
    private static final double RULE_Y = 192.0;
    private static final double RULE_ALPHA = 0.6;
    private static final double STRAPLINE_LEFT = 154.0;
    private static final double STRAPLINE_BASELINE = 236.0;
    private static final double STRAPLINE_ALPHA = 0.92;

    private Heading() {
    }

    /**
     * Paints the heading of a screen.
     *
     * @param canvas the painter
     * @param title the name of the screen, in capitals
     * @param strapline the line under it
     */
    public static void paint(Canvas canvas, String title, String strapline) {
        canvas.text(title, Type.SCREEN_TITLE, Palette.alpha(Palette.IVORY, TITLE_ALPHA), LEFT, TITLE_BASELINE,
                Canvas.LEFT);
        canvas.rule(RULE_LEFT, RULE_RIGHT, RULE_Y, Palette.GOLD, RULE_ALPHA, false);
        canvas.text(strapline, Type.SCREEN_STRAPLINE, Palette.alpha(Palette.GOLD, STRAPLINE_ALPHA), STRAPLINE_LEFT,
                STRAPLINE_BASELINE, Canvas.LEFT);
    }
}
