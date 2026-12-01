package view.stage;

/**
 * A face-up card relit for one slot: the slot's white-face and black-face
 * sprites combined through the face artwork,
 * {@code premultiplied = black + albedo * (white - black)}, with the alpha of
 * the sprites. It also gives the light each apparition's lamp adds on this
 * card, relit through the same artwork.
 */
public final class LitCard {
    private final StagePack pack;
    private final int slot;
    private final int x;
    private final int y;
    private final int width;
    private final int height;
    private final float[] rgb;
    private final float[] alpha;
    private final float[] albedo;
    private final Patch patch;
    private final Patch[][] spill;
    private final boolean[][] spillReady;

    LitCard(StagePack pack, int slot, int[] rect, float[] rgb, float[] alpha, float[] albedo) {
        this.pack = pack;
        this.slot = slot;
        this.x = rect[0];
        this.y = rect[1];
        this.width = rect[2];
        this.height = rect[3];
        this.rgb = rgb;
        this.alpha = alpha;
        this.albedo = albedo;
        this.patch = new Patch(this.x, this.y, this.width, this.height, rgb);
        this.spill = new Patch[pack.slotCount()][StagePack.KINDS];
        this.spillReady = new boolean[pack.slotCount()][StagePack.KINDS];
    }

    /**
     * The slot the card is relit for.
     *
     * @return the slot index
     */
    public int slot() {
        return this.slot;
    }

    /**
     * Frame x of the left column.
     *
     * @return x in pixels
     */
    public int x() {
        return this.x;
    }

    /**
     * Frame y of the top row.
     *
     * @return y in pixels
     */
    public int y() {
        return this.y;
    }

    /**
     * Width of the card rectangle.
     *
     * @return the width in pixels
     */
    public int width() {
        return this.width;
    }

    /**
     * Height of the card rectangle.
     *
     * @return the height in pixels
     */
    public int height() {
        return this.height;
    }

    /**
     * Premultiplied linear RGB.
     *
     * @return three values per pixel; shared, do not modify
     */
    public float[] rgb() {
        return this.rgb;
    }

    /**
     * Alpha (card coverage and the shadow it lays on the felt).
     *
     * @return one value per pixel; shared, do not modify
     */
    public float[] alpha() {
        return this.alpha;
    }

    /**
     * The filtered artwork: the albedo of the face at every pixel of the rectangle.
     *
     * @return three values per pixel; shared, do not modify
     */
    public float[] albedo() {
        return this.albedo;
    }

    /**
     * The same RGB as a patch a moving card can be resampled from.
     *
     * @return the patch view
     */
    public Patch patch() {
        return this.patch;
    }

    /**
     * The light the lamp of an apparition adds on this card at steady
     * strength. Worked out on first use.
     *
     * @param lamp the slot index of the apparition
     * @param kind how that apparition stands, {@link StagePack#KIND_FIGURE} or {@link StagePack#KIND_BUST}
     * @return the light as linear RGB over its own rectangle, or null if that
     *         lamp does not reach the card
     */
    public synchronized Patch spill(int lamp, int kind) {
        if (!this.spillReady[lamp][kind]) {
            this.spill[lamp][kind] = this.pack.relightSpill(this, lamp, kind);
            this.spillReady[lamp][kind] = true;
        }
        return this.spill[lamp][kind];
    }
}
