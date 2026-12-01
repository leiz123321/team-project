package view.stage;

/**
 * Kinds of sprite groups in the painter's order of the pack (the manifest key
 * {@code order}).
 */
public final class PaintOrder {
    /** A card slot: the card, then the light its apparition spills. */
    public static final int SLOT = 0;
    /** A chip spot: its columns in denomination order, each followed by the light spilled on it. */
    public static final int SPOT = 1;
    /** A dealer button, followed by the light spilled on it. */
    public static final int BUTTON = 2;

    private PaintOrder() {
    }
}
