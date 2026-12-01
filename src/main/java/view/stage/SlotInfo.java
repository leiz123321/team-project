package view.stage;

/**
 * Everything the manifest records about one card slot: where the card lies in
 * the world and in the frame, and where its apparition stands. Arrays returned
 * by the getters are shared and must not be modified.
 */
public final class SlotInfo {
    private static final int VECTOR_VALUES = 3;
    private static final int CORNER_VALUES = 8;
    private static final int BOUNDS_VALUES = 4;

    private final String id;
    private final int index;
    private final double[] centre;
    private final double cardYaw;
    private final int[] rect;
    private final int[] downRect;
    private final int[][] lampRect = new int[StagePack.KINDS][];
    private final double[] corners;
    private final double[] cornersDown;
    private final double[] bounds;
    private final double[] apparitionRoot;
    private final double apparitionPhase;
    private final double apparitionWidth;
    private final double apparitionHeight;
    private final double[] position;
    private final double[][] lampPosition = new double[StagePack.KINDS][];
    private final double[][] kindRoot = new double[StagePack.KINDS][];
    private final double[] kindScale = new double[StagePack.KINDS];
    private final double[] kindSink = new double[StagePack.KINDS];
    private final double[][] kindRise = new double[StagePack.KINDS][];

    SlotInfo(Manifest manifest, String id, int index) {
        String prefix = "slot." + id + ".";
        this.id = id;
        this.index = index;
        this.centre = manifest.numbers(prefix + "centre", VECTOR_VALUES);
        this.cardYaw = manifest.number(prefix + "cardYaw");
        this.rect = manifest.rectangle(prefix + "rect");
        this.downRect = manifest.rectangle(prefix + "down.rect");
        for (int kind = 0; kind < StagePack.KINDS; kind++) {
            String name = StagePack.kindName(kind);
            this.lampRect[kind] = manifest.rectangle(prefix + "lamp." + name + ".rect");
            this.lampPosition[kind] = manifest.numbers(prefix + "lamp." + name + ".position", VECTOR_VALUES);
            this.kindRoot[kind] = manifest.numbers(prefix + "apparition." + name + ".root", VECTOR_VALUES);
            this.kindScale[kind] = manifest.number(prefix + "apparition." + name + ".scale");
            this.kindSink[kind] = manifest.number(prefix + "apparition." + name + ".sink");
            this.kindRise[kind] = manifest.numbers(prefix + "apparition." + name + ".rise", 2);
        }
        this.position = manifest.numbers(prefix + "position", VECTOR_VALUES);
        this.corners = manifest.numbers(prefix + "corners", CORNER_VALUES);
        this.cornersDown = manifest.numbers(prefix + "corners.down", CORNER_VALUES);
        this.bounds = manifest.numbers(prefix + "bounds", BOUNDS_VALUES);
        this.apparitionRoot = manifest.numbers(prefix + "apparition.root", VECTOR_VALUES);
        this.apparitionPhase = manifest.number(prefix + "apparition.phase");
        this.apparitionWidth = manifest.number(prefix + "apparition.width");
        this.apparitionHeight = manifest.number(prefix + "apparition.height");
    }

    /**
     * The slot id as the manifest spells it, for example {@code community_1}.
     *
     * @return the id
     */
    public String id() {
        return this.id;
    }

    /**
     * Position of the slot in {@code slot.ids}; equals the ordinal of the
     * matching {@link Stage.Slot}.
     *
     * @return the index
     */
    public int index() {
        return this.index;
    }

    /**
     * Where the card actually lies: world x, y, z of its centre in metres.
     *
     * @return three values
     */
    public double[] centre() {
        return this.centre;
    }

    /**
     * Rotation of the lying card about the vertical axis.
     *
     * @return the angle in radians
     */
    public double cardYaw() {
        return this.cardYaw;
    }

    /**
     * Frame rectangle of the white-face and black-face sprites.
     *
     * @return x, y, width, height
     */
    public int[] rect() {
        return this.rect;
    }

    /**
     * Frame rectangle of the face-down sprite.
     *
     * @return x, y, width, height
     */
    public int[] downRect() {
        return this.downRect;
    }

    /**
     * Frame rectangle of the layer that holds the light of this slot's
     * apparition on the bare table.
     *
     * @param kind how the apparition stands, {@link StagePack#KIND_FIGURE} or {@link StagePack#KIND_BUST}
     * @return x, y, width, height
     */
    public int[] lampRect(int kind) {
        return this.lampRect[kind];
    }

    /**
     * Where the lamp inside this slot's apparition hangs at rest.
     *
     * @param kind how the apparition stands
     * @return world x, y, z in metres
     */
    public double[] lampPosition(int kind) {
        return this.lampPosition[kind];
    }

    /**
     * Nominal centre of a card in this slot (without the dealt-by-hand offset).
     *
     * @return world x, y, z in metres
     */
    public double[] position() {
        return this.position;
    }

    /**
     * Foot of the image plane of an apparition of a kind at rest. The root of
     * a bust lies below the table: its body begins at the rise window.
     *
     * @param kind how the apparition stands
     * @return world x, y, z in metres
     */
    public double[] apparitionRoot(int kind) {
        return this.kindRoot[kind];
    }

    /**
     * Scale of an apparition of a kind about its root.
     *
     * @param kind how the apparition stands
     * @return 1 for a figure, the court scale for a bust
     */
    public double apparitionScale(int kind) {
        return this.kindScale[kind];
    }

    /**
     * How far the root of an apparition of a kind is lowered.
     *
     * @param kind how the apparition stands
     * @return the sink in metres, 0 for a figure
     */
    public double apparitionSink(int kind) {
        return this.kindSink[kind];
    }

    /**
     * Rise window of the body of an apparition of a kind, in v of the image
     * (0 at the bottom): absent below the first value, whole above the second.
     *
     * @param kind how the apparition stands
     * @return two values
     */
    public double[] apparitionRise(int kind) {
        return this.kindRise[kind];
    }

    /**
     * Pixel corners of the printed face when the card lies face up, for
     * texture uv (0,0), (1,0), (1,1), (0,1).
     *
     * @return x0,y0,...,x3,y3
     */
    public double[] corners() {
        return this.corners;
    }

    /**
     * Pixel corners of the back when the card lies face down, same order.
     *
     * @return x0,y0,...,x3,y3
     */
    public double[] cornersDown() {
        return this.cornersDown;
    }

    /**
     * Bounding box of the card's top side in the frame.
     *
     * @return x, y, width, height in fractional pixels
     */
    public double[] bounds() {
        return this.bounds;
    }

    /**
     * Foot of the image plane of a full figure at rest: world x, y, z.
     *
     * @return three values in metres
     */
    public double[] apparitionRoot() {
        return this.apparitionRoot;
    }

    /**
     * Phase offset of this slot's apparition in the clock formulas.
     *
     * @return the phase in radians
     */
    public double apparitionPhase() {
        return this.apparitionPhase;
    }

    /**
     * Width of the image plane of a full figure; a bust is scaled about its root.
     *
     * @return the width in metres
     */
    public double apparitionWidth() {
        return this.apparitionWidth;
    }

    /**
     * Height of the image plane of a full figure; a bust is scaled about its root.
     *
     * @return the height in metres
     */
    public double apparitionHeight() {
        return this.apparitionHeight;
    }
}
