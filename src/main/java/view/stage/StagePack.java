package view.stage;

import java.awt.image.BufferedImage;
import java.awt.image.Raster;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;

/**
 * The asset pack exported from the 3D project: its manifest and its images,
 * loaded through the classpath from a base path, lazily, and cached. A second
 * pack (another camera) is simply another instance with another base path.
 *
 * <p>Sprites are read by the rendering thread; card faces and relit cards may
 * also be prepared ahead of time on a background thread, so those two caches
 * are safe to use from several threads.
 */
public final class StagePack {
    /** Classpath location of the pack that ships with the game. */
    public static final String DEFAULT_BASE = "/stage";
    /** Card id of a card whose face is not known (it shows its back). */
    public static final String BACK = "back";

    /** Kind of apparition: the whole picture of a card that is not a court card. */
    public static final int KIND_FIGURE = 0;
    /** Kind of apparition: a court card, standing as the upright half of its picture, enlarged and lowered. */
    public static final int KIND_BUST = 1;
    /** Number of kinds of apparition; every layer a lamp lights exists once per kind. */
    public static final int KINDS = 2;

    /** Per cent of what is still owed that each denomination but the smallest pays, in denomination order. */
    private static final int[] SHARES = {50, 70, 80};
    /** Per cent of what the second smallest denomination could pay that is left to the smallest as change. */
    private static final int CHANGE = 15;
    /** Per cent of one chip that the largest denomination rounds up. */
    private static final int LARGEST_BIAS = 25;
    private static final int PERCENT = 100;
    /** Points taken round each rim of a column of chips when its outline is measured. */
    private static final int RIM_STEPS = 24;
    private static final String MANIFEST_FILE = "stage.properties";
    private static final String SUPPORTED_TRANSFER = "srgb";
    private static final String SUPPORTED_VERSION = "3";
    private static final String[] KIND_NAMES = {"figure", "bust"};
    private static final String COURT_AS_BUST = "bust";
    /**
     * How many relit cards and faces are kept: a hand shows nine cards, so
     * these are the cards of the hand on the table, the two being prepared
     * for the next, and a few more. They are small.
     */
    private static final int CARD_CACHE_LIMIT = 22;
    private static final int CARD_CACHE_KEPT = 14;
    /**
     * How many apparitions' maps are kept. They are large, some twelve
     * megabytes each, so no more are kept than can be wanted at once: the
     * nine that may stand on the table and the two hole cards being prepared
     * for the next hand.
     */
    private static final int APPARITION_CACHE_LIMIT = 12;
    private static final int APPARITION_CACHE_KEPT = 11;
    private static final int BUTTONS = 2;
    private static final String[] BUTTON_IDS = {"human", "opponent"};

    private final String base;
    private final Manifest manifest;
    private final Camera camera;
    private final int width;
    private final int height;
    private final float[] linear8;
    private final double exposure;
    private final SlotInfo[] slots;
    private final SpotInfo[] spots;
    private final String[] denominations;
    private final int[] denominationValues;
    private final int maxColumn;
    private final double chipRadius;
    private final double chipHeight;
    private final int[] orderKinds;
    private final int[] orderIndices;
    private final Set<String> cardIds;
    private final Set<String> bustIds;
    private final FaceFilter faceFilter;

    private float[] plate;
    private final Sprite[] slotWhite;
    private final Sprite[] slotBlack;
    private final Sprite[] slotDown;
    // Layers lit by an apparition's lamp: the last index is the kind of the apparition that owns the lamp.
    private final LightLayer[][] lamps;
    private final LightLayer[][][] slotSpillWhite;
    private final LightLayer[][][] slotSpillBlack;
    private final LightLayer[][][] slotSpillDown;
    private final boolean[][][] slotSpillProbed;
    private final boolean[][][] slotSpillDownProbed;
    private final Patch[] downPatches;
    private final Sprite[] buttons = new Sprite[BUTTONS];
    private final LightLayer[][][] buttonSpill;
    private final boolean[][][] buttonSpillProbed;
    private final Sprite[][][] chips;
    private final LightLayer[][][][][] chipSpill;
    private final boolean[][][][][] chipSpillProbed;
    private final int[][][][] chipRects;

    private final RecentCache<FaceTexture> faces = new RecentCache<>(CARD_CACHE_LIMIT, CARD_CACHE_KEPT);
    private final RecentCache<ApparitionMaps> apparitions = new RecentCache<>(APPARITION_CACHE_LIMIT,
            APPARITION_CACHE_KEPT);
    private final RecentCache<LitCard> litCards = new RecentCache<>(CARD_CACHE_LIMIT, CARD_CACHE_KEPT);
    private ExecutorService prefetcher;

    private StagePack(String base) {
        this.base = base;
        this.manifest = Manifest.load(base + "/" + MANIFEST_FILE);
        if (!SUPPORTED_VERSION.equals(this.manifest.text("pack.version"))) {
            throw new IllegalStateException("this engine reads pack.version " + SUPPORTED_VERSION + "; "
                    + this.manifest.source() + " is version " + this.manifest.text("pack.version"));
        }
        if (!SUPPORTED_TRANSFER.equals(this.manifest.text("encoding.transfer"))) {
            throw new IllegalStateException("unknown encoding.transfer in " + this.manifest.source());
        }
        if (!Arrays.equals(KIND_NAMES, this.manifest.list("apparition.kinds"))) {
            throw new IllegalStateException("unknown apparition.kinds in " + this.manifest.source());
        }
        this.camera = new Camera(this.manifest);
        this.width = this.manifest.integer("frame.width");
        this.height = this.manifest.integer("frame.height");
        this.exposure = this.manifest.number("encoding.exposure");
        this.linear8 = ColorMath.linearTable8(this.exposure);
        this.faceFilter = new FaceFilter(this.manifest);

        this.denominations = this.manifest.list("chips.denominations");
        this.denominationValues = new int[this.denominations.length];
        for (int i = 0; i < this.denominations.length; i++) {
            this.denominationValues[i] = Integer.parseInt(this.denominations[i]);
        }
        this.maxColumn = this.manifest.integer("chips.max");
        this.chipRadius = this.manifest.number("chip.radius");
        this.chipHeight = this.manifest.number("chip.height");

        String[] slotIds = this.manifest.list("slot.ids");
        this.slots = new SlotInfo[slotIds.length];
        for (int i = 0; i < slotIds.length; i++) {
            this.slots[i] = new SlotInfo(this.manifest, slotIds[i], i);
        }
        String[] spotIds = this.manifest.list("spot.ids");
        this.spots = new SpotInfo[spotIds.length];
        for (int i = 0; i < spotIds.length; i++) {
            this.spots[i] = new SpotInfo(this.manifest, spotIds[i], i, this.denominations);
        }

        String[] order = this.manifest.list("order");
        this.orderKinds = new int[order.length];
        this.orderIndices = new int[order.length];
        parseOrder(order, slotIds, spotIds);

        this.cardIds = new HashSet<>(Arrays.asList(this.manifest.list("faces.ids")));
        this.bustIds = new HashSet<>();
        if (COURT_AS_BUST.equals(this.manifest.text("apparition.court"))) {
            this.bustIds.addAll(Arrays.asList(this.manifest.list("apparition.court.ids")));
        }

        int slotCount = this.slots.length;
        int spotCount = this.spots.length;
        int columns = this.denominations.length;
        this.slotWhite = new Sprite[slotCount];
        this.slotBlack = new Sprite[slotCount];
        this.slotDown = new Sprite[slotCount];
        this.lamps = new LightLayer[slotCount][KINDS];
        this.slotSpillWhite = new LightLayer[slotCount][slotCount][KINDS];
        this.slotSpillBlack = new LightLayer[slotCount][slotCount][KINDS];
        this.slotSpillDown = new LightLayer[slotCount][slotCount][KINDS];
        this.slotSpillProbed = new boolean[slotCount][slotCount][KINDS];
        this.slotSpillDownProbed = new boolean[slotCount][slotCount][KINDS];
        this.downPatches = new Patch[slotCount];
        this.buttonSpill = new LightLayer[BUTTONS][slotCount][KINDS];
        this.buttonSpillProbed = new boolean[BUTTONS][slotCount][KINDS];
        this.chips = new Sprite[spotCount][columns][this.maxColumn + 1];
        this.chipSpill = new LightLayer[spotCount][columns][this.maxColumn + 1][slotCount][KINDS];
        this.chipSpillProbed = new boolean[spotCount][columns][this.maxColumn + 1][slotCount][KINDS];
        this.chipRects = new int[spotCount][columns][this.maxColumn + 1][];
    }

    /**
     * Loads the pack that ships with the game.
     *
     * @return the pack
     */
    public static StagePack load() {
        return load(DEFAULT_BASE);
    }

    /**
     * Loads a pack from a classpath location.
     *
     * @param base the absolute classpath directory of the pack, for example {@code /stage}
     * @return the pack
     */
    public static StagePack load(String base) {
        ImageIO.setUseCache(false);
        return new StagePack(base);
    }

    private void parseOrder(String[] order, String[] slotIds, String[] spotIds) {
        Map<String, Integer> kinds = new HashMap<>();
        kinds.put("slot", PaintOrder.SLOT);
        kinds.put("spot", PaintOrder.SPOT);
        kinds.put("button", PaintOrder.BUTTON);
        for (int i = 0; i < order.length; i++) {
            int dot = order[i].indexOf('.');
            String kind = order[i].substring(0, dot);
            String id = order[i].substring(dot + 1);
            Integer code = kinds.get(kind);
            if (code == null) {
                throw new IllegalStateException("unknown item in the paint order: " + order[i]);
            }
            String[] ids = code == PaintOrder.SLOT ? slotIds : code == PaintOrder.SPOT ? spotIds : BUTTON_IDS;
            int index = Arrays.asList(ids).indexOf(id);
            if (index < 0) {
                throw new IllegalStateException("unknown id in the paint order: " + order[i]);
            }
            this.orderKinds[i] = code;
            this.orderIndices[i] = index;
        }
    }

    // -- Manifest data --------------------------------------------------------

    /**
     * The manifest of the pack.
     *
     * @return the manifest
     */
    public Manifest manifest() {
        return this.manifest;
    }

    /**
     * The game camera.
     *
     * @return the camera
     */
    public Camera camera() {
        return this.camera;
    }

    /**
     * Frame width.
     *
     * @return the width in pixels
     */
    public int width() {
        return this.width;
    }

    /**
     * Frame height.
     *
     * @return the height in pixels
     */
    public int height() {
        return this.height;
    }

    /**
     * The table that decodes 8-bit layer samples to scene-linear light.
     *
     * @return 256 values; shared, do not modify
     */
    public float[] linear8() {
        return this.linear8;
    }

    /**
     * Number of card slots.
     *
     * @return the count
     */
    public int slotCount() {
        return this.slots.length;
    }

    /**
     * A card slot.
     *
     * @param index the slot index, the ordinal of a {@link Stage.Slot}
     * @return its manifest data
     */
    public SlotInfo slot(int index) {
        return this.slots[index];
    }

    /**
     * Number of chip spots.
     *
     * @return the count
     */
    public int spotCount() {
        return this.spots.length;
    }

    /**
     * A chip spot.
     *
     * @param index the spot index, the ordinal of a {@link Stage.Spot}
     * @return its manifest data
     */
    public SpotInfo spot(int index) {
        return this.spots[index];
    }

    /**
     * Number of chip columns in a spot (one per denomination).
     *
     * @return the count
     */
    public int columnCount() {
        return this.denominations.length;
    }

    /**
     * Tallest chip column that has a sprite.
     *
     * @return the number of chips
     */
    public int maxColumn() {
        return this.maxColumn;
    }

    /**
     * Number of items in the painter's order.
     *
     * @return the count
     */
    public int orderCount() {
        return this.orderKinds.length;
    }

    /**
     * Kind of an item of the painter's order.
     *
     * @param position the position in the order
     * @return {@link PaintOrder#SLOT}, {@link PaintOrder#SPOT} or {@link PaintOrder#BUTTON}
     */
    public int orderKind(int position) {
        return this.orderKinds[position];
    }

    /**
     * Index of an item of the painter's order within its kind.
     *
     * @param position the position in the order
     * @return a slot index, a spot index, or a button index (0 human, 1 opponent)
     */
    public int orderIndex(int position) {
        return this.orderIndices[position];
    }

    /**
     * Whether an id names one of the 52 faces.
     *
     * @param cardId the id, for example {@code 10S}
     * @return true for a known face; false for {@link #BACK} and anything else
     */
    public boolean isFace(String cardId) {
        return cardId != null && this.cardIds.contains(cardId);
    }

    /**
     * How the apparition of a card stands: a court card as a bust, every
     * other card as a full figure.
     *
     * @param cardId a face id
     * @return {@link #KIND_BUST} or {@link #KIND_FIGURE}
     */
    public int kindOf(String cardId) {
        return this.bustIds.contains(cardId) ? KIND_BUST : KIND_FIGURE;
    }

    /**
     * The name of a kind of apparition as the manifest spells it.
     *
     * @param kind {@link #KIND_FIGURE} or {@link #KIND_BUST}
     * @return {@code figure} or {@code bust}
     */
    public static String kindName(int kind) {
        return KIND_NAMES[kind];
    }

    /**
     * Breaks an amount down into chip columns the way a croupier pays it out:
     * a mix of every colour rather than the fewest chips. From the largest
     * denomination down, each one pays a fixed share of what is still owed
     * ({@link #SHARES}); the largest rounds a quarter of a chip up, so that a
     * starting stack sits in the middle of its band and does not change
     * colour at the first bet. The second smallest pays all it can but for a
     * little change ({@link #CHANGE}), which the smallest pays, so that a
     * small bet is a few whole chips. A column that
     * would stand taller than the tallest sprite passes chips up to the next
     * denomination; more than that shows as the tallest column.
     *
     * @param amount the amount; negative counts as zero
     * @param out receives the chips per column, in denomination order
     */
    public void breakdown(int amount, int[] out) {
        int[] values = this.denominationValues;
        int last = values.length - 1;
        int rest = Math.max(0, amount);
        for (int i = 0; i < last; i++) {
            int n;
            if (i == last - 1) {
                // Everything it can pay, less the small change left to the smallest denomination.
                n = rest / values[i] - CHANGE * rest / (PERCENT * values[i]);
            }
            else {
                int share = i < SHARES.length ? SHARES[i] : PERCENT;
                int bias = i == 0 ? LARGEST_BIAS * values[i] : 0;
                n = Math.min((share * rest + bias) / (PERCENT * values[i]), rest / values[i]);
            }
            out[i] = n;
            rest -= n * values[i];
        }
        out[last] = rest / values[last];
        for (int i = last; i > 0; i--) {
            if (out[i] > this.maxColumn && values[i - 1] % values[i] == 0) {
                int perChip = values[i - 1] / values[i];
                int chips = (out[i] - this.maxColumn + perChip - 1) / perChip;
                out[i] -= chips * perChip;
                out[i - 1] += chips;
            }
        }
        for (int i = 0; i <= last; i++) {
            out[i] = Math.min(this.maxColumn, out[i]);
        }
    }

    // -- Images ---------------------------------------------------------------

    /**
     * The empty table in scene-linear light.
     *
     * @return {@code width * height * 3} values, row 0 first; shared, do not modify
     */
    public synchronized float[] plate() {
        if (this.plate == null) {
            Raster raster = read(this.manifest.text("plate.file"));
            if (raster.getWidth() != this.width || raster.getHeight() != this.height
                    || raster.getNumBands() != Patch.CHANNELS) {
                throw new IllegalStateException("plate has the wrong shape");
            }
            float[] decode = ColorMath.linearTable16(this.exposure);
            int[] row = new int[this.width * Patch.CHANNELS];
            float[] out = new float[this.width * this.height * Patch.CHANNELS];
            for (int y = 0; y < this.height; y++) {
                raster.getPixels(0, y, this.width, 1, row);
                int offset = y * this.width * Patch.CHANNELS;
                for (int i = 0; i < row.length; i++) {
                    out[offset + i] = decode[row[i]];
                }
            }
            this.plate = out;
        }
        return this.plate;
    }

    /**
     * The card lying in a slot with a pure white face.
     *
     * @param slot the slot index
     * @return the sprite
     */
    public synchronized Sprite slotWhite(int slot) {
        if (this.slotWhite[slot] == null) {
            String prefix = "slot." + this.slots[slot].id() + ".";
            this.slotWhite[slot] = sprite(this.manifest.text(prefix + "file.white"), this.slots[slot].rect());
        }
        return this.slotWhite[slot];
    }

    /**
     * The card lying in a slot with a pure black face.
     *
     * @param slot the slot index
     * @return the sprite
     */
    public synchronized Sprite slotBlack(int slot) {
        if (this.slotBlack[slot] == null) {
            String prefix = "slot." + this.slots[slot].id() + ".";
            this.slotBlack[slot] = sprite(this.manifest.text(prefix + "file.black"), this.slots[slot].rect());
        }
        return this.slotBlack[slot];
    }

    /**
     * The card lying face down in a slot, exactly as the 3D runtime renders it.
     *
     * @param slot the slot index
     * @return the sprite
     */
    public synchronized Sprite slotDown(int slot) {
        if (this.slotDown[slot] == null) {
            String prefix = "slot." + this.slots[slot].id() + ".";
            this.slotDown[slot] = sprite(this.manifest.text(prefix + "file.down"), this.slots[slot].downRect());
        }
        return this.slotDown[slot];
    }

    /**
     * The face-down card of a slot as decoded linear RGB, for moving cards.
     *
     * @param slot the slot index
     * @return the patch
     */
    public synchronized Patch downPatch(int slot) {
        if (this.downPatches[slot] == null) {
            Sprite sprite = slotDown(slot);
            byte[] samples = sprite.samples();
            int pixels = sprite.width() * sprite.height();
            float[] rgb = new float[pixels * Patch.CHANNELS];
            for (int i = 0; i < pixels; i++) {
                for (int c = 0; c < Patch.CHANNELS; c++) {
                    rgb[Patch.CHANNELS * i + c] = this.linear8[samples[Sprite.CHANNELS * i + c] & ColorMath.MAX_8];
                }
            }
            this.downPatches[slot] = new Patch(sprite.x(), sprite.y(), sprite.width(), sprite.height(), rgb);
        }
        return this.downPatches[slot];
    }

    /**
     * The light the lamp of a slot's apparition throws on the bare table
     * (cloth, rail and deck), at steady strength. The lamp of a bust hangs
     * lower than that of a figure, so there is a layer per kind.
     *
     * @param slot the slot index of the apparition
     * @param kind how that apparition stands, {@link #KIND_FIGURE} or {@link #KIND_BUST}
     * @return the additive layer
     */
    public synchronized LightLayer lamp(int slot, int kind) {
        if (this.lamps[slot][kind] == null) {
            String prefix = "slot." + this.slots[slot].id() + ".lamp." + KIND_NAMES[kind] + ".";
            this.lamps[slot][kind] = light(this.manifest.text(prefix + "file"), this.slots[slot].lampRect(kind));
        }
        return this.lamps[slot][kind];
    }

    /**
     * The light the lamp of an apparition adds on the face-up card of a
     * slot, for a white or a black face.
     *
     * @param slot the slot index of the card
     * @param lamp the slot index of the apparition
     * @param kind how that apparition stands (not the kind of the lit card)
     * @param white true for the white-face layer, false for the black-face layer
     * @return the additive layer, or null if that lamp does not reach the card
     */
    public synchronized LightLayer slotSpill(int slot, int lamp, int kind, boolean white) {
        if (!this.slotSpillProbed[slot][lamp][kind]) {
            this.slotSpillProbed[slot][lamp][kind] = true;
            String key = "slot." + this.slots[slot].id() + ".spill." + this.slots[lamp].id() + "."
                    + KIND_NAMES[kind] + ".rect";
            if (this.manifest.has(key)) {
                int[] rect = this.manifest.rectangle(key);
                this.slotSpillWhite[slot][lamp][kind] = light(spillFile("white", slot, lamp, kind), rect);
                this.slotSpillBlack[slot][lamp][kind] = light(spillFile("black", slot, lamp, kind), rect);
            }
        }
        return white ? this.slotSpillWhite[slot][lamp][kind] : this.slotSpillBlack[slot][lamp][kind];
    }

    /**
     * The light the lamp of an apparition adds on the face-down card of a slot.
     *
     * @param slot the slot index of the card
     * @param lamp the slot index of the apparition
     * @param kind how that apparition stands (not the kind of the lit card)
     * @return the additive layer, or null if that lamp does not reach the card
     */
    public synchronized LightLayer slotSpillDown(int slot, int lamp, int kind) {
        if (!this.slotSpillDownProbed[slot][lamp][kind]) {
            this.slotSpillDownProbed[slot][lamp][kind] = true;
            String key = "slot." + this.slots[slot].id() + ".spill." + this.slots[lamp].id() + "."
                    + KIND_NAMES[kind] + ".down.rect";
            if (this.manifest.has(key)) {
                this.slotSpillDown[slot][lamp][kind] = light(spillFile("down", slot, lamp, kind),
                        this.manifest.rectangle(key));
            }
        }
        return this.slotSpillDown[slot][lamp][kind];
    }

    private String spillFile(String face, int slot, int lamp, int kind) {
        return this.manifest.text("slot.spill.pattern." + face)
                .replace("{slot}", this.slots[slot].id())
                .replace("{lamp}", this.slots[lamp].id())
                .replace("{kind}", KIND_NAMES[kind]);
    }

    /**
     * The dealer button.
     *
     * @param who 0 for the button in front of the human, 1 for the opponent's
     * @return the sprite
     */
    public synchronized Sprite button(int who) {
        if (this.buttons[who] == null) {
            String prefix = "button." + BUTTON_IDS[who] + ".";
            this.buttons[who] = sprite(this.manifest.text(prefix + "file"), this.manifest.rectangle(prefix + "rect"));
        }
        return this.buttons[who];
    }

    /**
     * The light the apparition of a slot adds on a dealer button.
     *
     * @param who 0 for the human's button, 1 for the opponent's
     * @param slot the slot index of the apparition
     * @param kind how that apparition stands
     * @return the additive layer, or null if that apparition does not reach the button
     */
    public synchronized LightLayer buttonSpill(int who, int slot, int kind) {
        if (!this.buttonSpillProbed[who][slot][kind]) {
            this.buttonSpillProbed[who][slot][kind] = true;
            String prefix = "button." + BUTTON_IDS[who] + ".spill." + this.slots[slot].id() + "."
                    + KIND_NAMES[kind] + ".";
            if (this.manifest.has(prefix + "rect")) {
                this.buttonSpill[who][slot][kind] = light(this.manifest.text(prefix + "file"),
                        this.manifest.rectangle(prefix + "rect"));
            }
        }
        return this.buttonSpill[who][slot][kind];
    }

    /**
     * A column of chips with its shadow.
     *
     * @param spot the spot index
     * @param column the column index in denomination order
     * @param count the number of chips, 1 to {@link #maxColumn()}
     * @return the sprite
     */
    public synchronized Sprite chip(int spot, int column, int count) {
        if (this.chips[spot][column][count] == null) {
            String file = fill(this.manifest.text("chips.pattern"), spot, column, count);
            this.chips[spot][column][count] = sprite(file, chipRect(spot, column, count));
        }
        return this.chips[spot][column][count];
    }

    /**
     * The part of the frame that the chips of a column themselves cover, as
     * the camera sees the column, without the shadow they throw. The sprite
     * of a column is larger: it holds the shadow too, which may reach far.
     *
     * @param spot the spot index
     * @param column the column index in denomination order
     * @param count the number of chips, 1 to {@link #maxColumn()}
     * @param out receives x, y, width, height in frame pixels
     */
    public void columnBounds(int spot, int column, int count, double[] out) {
        SpotInfo info = this.spots[spot];
        double top = count * this.chipHeight;
        double[] point = new double[2];
        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (int step = 0; step < RIM_STEPS; step++) {
            double angle = 2 * Math.PI * step / RIM_STEPS;
            double x = info.columnX(column) + this.chipRadius * Math.cos(angle);
            double z = info.columnZ(column) + this.chipRadius * Math.sin(angle);
            for (int rim = 0; rim < 2; rim++) {
                this.camera.project(x, rim * top, z, point);
                minX = Math.min(minX, point[0]);
                minY = Math.min(minY, point[1]);
                maxX = Math.max(maxX, point[0]);
                maxY = Math.max(maxY, point[1]);
            }
        }
        out[0] = minX;
        out[1] = minY;
        out[2] = maxX - minX;
        out[3] = maxY - minY;
    }

    /**
     * Frame rectangle of a chip column sprite, without loading the image.
     *
     * @param spot the spot index
     * @param column the column index in denomination order
     * @param count the number of chips, 1 to {@link #maxColumn()}
     * @return x, y, width, height; shared, do not modify
     */
    public synchronized int[] chipRect(int spot, int column, int count) {
        if (this.chipRects[spot][column][count] == null) {
            this.chipRects[spot][column][count] = this.manifest.rectangle(chipKey(spot, column, count) + "rect");
        }
        return this.chipRects[spot][column][count];
    }

    /**
     * The light the apparition of a slot adds on a chip column.
     *
     * @param spot the spot index
     * @param column the column index in denomination order
     * @param count the number of chips
     * @param slot the slot index of the apparition
     * @param kind how that apparition stands
     * @return the additive layer, or null if that apparition does not reach the column
     */
    public synchronized LightLayer chipSpill(int spot, int column, int count, int slot, int kind) {
        if (!this.chipSpillProbed[spot][column][count][slot][kind]) {
            this.chipSpillProbed[spot][column][count][slot][kind] = true;
            String key = chipKey(spot, column, count) + "spill." + this.slots[slot].id() + "."
                    + KIND_NAMES[kind] + ".rect";
            if (this.manifest.has(key)) {
                String file = fill(this.manifest.text("chips.spill.pattern"), spot, column, count)
                        .replace("{slot}", this.slots[slot].id())
                        .replace("{kind}", KIND_NAMES[kind]);
                this.chipSpill[spot][column][count][slot][kind] = light(file, this.manifest.rectangle(key));
            }
        }
        return this.chipSpill[spot][column][count][slot][kind];
    }

    private String chipKey(int spot, int column, int count) {
        return "chips." + this.spots[spot].id() + "." + this.denominations[column] + "." + count + ".";
    }

    private String fill(String pattern, int spot, int column, int count) {
        return pattern.replace("{spot}", this.spots[spot].id())
                .replace("{denomination}", this.denominations[column])
                .replace("{n}", Integer.toString(count));
    }

    /**
     * The artwork of a face with its mip chain. Only the faces asked for most
     * recently are kept; another is read from the pack again.
     *
     * @param cardId a face id
     * @return the texture
     */
    public FaceTexture face(String cardId) {
        if (!isFace(cardId)) {
            throw new IllegalArgumentException("not a card face: " + cardId);
        }
        return this.faces.get(cardId, () -> {
            String file = this.manifest.text("faces.pattern").replace("{id}", cardId);
            Raster raster = read(file);
            int w = this.manifest.integer("faces.width");
            int h = this.manifest.integer("faces.height");
            if (raster.getWidth() != w || raster.getHeight() != h || raster.getNumBands() != Patch.CHANNELS) {
                throw new IllegalStateException("face " + cardId + " has the wrong shape");
            }
            return new FaceTexture(w, h, bytes(raster));
        });
    }

    /**
     * The maps the apparition of a card is made from: its figure mask, its
     * relief and its artwork, decoded. Like the faces, only those asked for
     * most recently are kept. Making them takes some milliseconds;
     * {@link #prefetch} does that ahead of time.
     *
     * @param cardId a face id
     * @return the maps
     */
    public ApparitionMaps apparition(String cardId) {
        if (!isFace(cardId)) {
            throw new IllegalArgumentException("not a card face: " + cardId);
        }
        return this.apparitions.get(cardId, () -> {
            int w = this.manifest.integer("apparition.map.width");
            int h = this.manifest.integer("apparition.map.height");
            Raster mask = read(this.manifest.text("apparition.mask.pattern").replace("{id}", cardId));
            Raster relief = read(this.manifest.text("apparition.relief.pattern").replace("{id}", cardId));
            if (mask.getWidth() != w || mask.getHeight() != h || mask.getNumBands() != ApparitionMaps.MASK_CHANNELS
                    || relief.getWidth() != w || relief.getHeight() != h
                    || relief.getNumBands() != ApparitionMaps.RELIEF_CHANNELS) {
                throw new IllegalStateException("apparition maps of " + cardId + " have the wrong shape");
            }
            return new ApparitionMaps(cardId, w, h, bytes(mask), bytes(relief),
                    this.manifest.numbers("apparition.paper." + cardId, Patch.CHANNELS), face(cardId),
                    this.manifest.number("apparition.relief.depth"),
                    this.manifest.number("apparition.relief.back"));
        });
    }

    /**
     * A face-up card relit for a slot. The first request for a card in a slot
     * filters the artwork through the slot's corner homography, which takes a
     * few milliseconds; {@link #prefetch} does that ahead of time.
     *
     * @param slot the slot index
     * @param cardId a face id
     * @return the relit card
     */
    public LitCard litCard(int slot, String cardId) {
        return this.litCards.get(slot + ":" + cardId, () -> relight(slot, cardId));
    }

    /**
     * Prepares a relit card and the maps of its apparition on a background
     * thread, so that the frames that first show them do not have to wait.
     *
     * @param slot the slot index
     * @param cardId a face id; anything else is ignored
     */
    public synchronized void prefetch(int slot, String cardId) {
        if (!isFace(cardId)) {
            return;
        }
        if (this.prefetcher == null) {
            this.prefetcher = Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "stage-prefetch");
                thread.setDaemon(true);
                return thread;
            });
        }
        this.prefetcher.execute(() -> {
            litCard(slot, cardId);
            apparition(cardId);
        });
    }

    private LitCard relight(int slot, String cardId) {
        SlotInfo info = this.slots[slot];
        int[] rect = info.rect();
        Sprite white = slotWhite(slot);
        Sprite black = slotBlack(slot);
        double[] unitSquare = {0, 0, 1, 0, 1, 1, 0, 1};
        Homography pixelToUv = Homography.between(info.corners(), unitSquare);
        float[] albedo = face(cardId).albedoMap(pixelToUv, rect, this.faceFilter);

        int pixels = rect[2] * rect[3];
        float[] rgb = new float[pixels * Patch.CHANNELS];
        float[] alpha = new float[pixels];
        byte[] w = white.samples();
        byte[] b = black.samples();
        float[] unit = ColorMath.unitTable8();
        for (int i = 0; i < pixels; i++) {
            for (int c = 0; c < Patch.CHANNELS; c++) {
                float dark = this.linear8[b[Sprite.CHANNELS * i + c] & ColorMath.MAX_8];
                float bright = this.linear8[w[Sprite.CHANNELS * i + c] & ColorMath.MAX_8];
                rgb[Patch.CHANNELS * i + c] = dark + albedo[Patch.CHANNELS * i + c] * (bright - dark);
            }
            alpha[i] = unit[w[Sprite.CHANNELS * i + Patch.CHANNELS] & ColorMath.MAX_8];
        }
        return new LitCard(this, slot, rect, rgb, alpha, albedo);
    }

    /**
     * What the lamp of an apparition adds on a relit card:
     * {@code black + albedo * (white - black)} of the two spill layers, with
     * the albedo of the card inside its rectangle and none outside it.
     *
     * @param card the relit card
     * @param lamp the slot index of the apparition
     * @param kind how that apparition stands
     * @return the light as linear RGB, or null if that lamp does not reach the card
     */
    Patch relightSpill(LitCard card, int lamp, int kind) {
        LightLayer white = slotSpill(card.slot(), lamp, kind, true);
        LightLayer black = slotSpill(card.slot(), lamp, kind, false);
        if (white == null) {
            return null;
        }
        float[] albedo = card.albedo();
        float[] rgb = new float[white.width() * white.height() * Patch.CHANNELS];
        for (int j = 0; j < white.height(); j++) {
            int y = white.y() + j - card.y();
            for (int i = 0; i < white.width(); i++) {
                int x = white.x() + i - card.x();
                boolean inside = x >= 0 && x < card.width() && y >= 0 && y < card.height();
                int source = LightLayer.CHANNELS * (j * white.width() + i);
                int surface = inside ? Patch.CHANNELS * (y * card.width() + x) : -1;
                for (int c = 0; c < Patch.CHANNELS; c++) {
                    float dark = this.linear8[black.samples()[source + c] & ColorMath.MAX_8];
                    float bright = this.linear8[white.samples()[source + c] & ColorMath.MAX_8];
                    rgb[source + c] = dark + (inside ? albedo[surface + c] : 0f) * (bright - dark);
                }
            }
        }
        return new Patch(white.x(), white.y(), white.width(), white.height(), rgb);
    }

    private Sprite sprite(String file, int[] rect) {
        Raster raster = read(file);
        if (raster.getWidth() != rect[2] || raster.getHeight() != rect[3] || raster.getNumBands() != Sprite.CHANNELS) {
            throw new IllegalStateException(file + " does not match its rectangle in the manifest");
        }
        return new Sprite(rect[0], rect[1], rect[2], rect[3], bytes(raster));
    }

    private LightLayer light(String file, int[] rect) {
        Raster raster = read(file);
        if (raster.getWidth() != rect[2] || raster.getHeight() != rect[3]
                || raster.getNumBands() != LightLayer.CHANNELS) {
            throw new IllegalStateException(file + " does not match its rectangle in the manifest");
        }
        return new LightLayer(rect[0], rect[1], rect[2], rect[3], bytes(raster));
    }

    /**
     * Reads the raw raster of an image of the pack. The samples are returned
     * as stored: premultiplied layers must not be un-premultiplied.
     *
     * @param file the file name relative to the pack
     * @return the raster
     */
    public Raster read(String file) {
        String resource = this.base + "/" + file;
        try (InputStream in = StagePack.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("pack image not found on the classpath: " + resource);
            }
            BufferedImage image = ImageIO.read(in);
            if (image == null) {
                throw new IllegalStateException("pack image cannot be decoded: " + resource);
            }
            return image.getRaster();
        }
        catch (IOException e) {
            throw new IllegalStateException("cannot read pack image " + resource, e);
        }
    }

    private static byte[] bytes(Raster raster) {
        int w = raster.getWidth();
        int bands = raster.getNumBands();
        int[] row = new int[w * bands];
        byte[] out = new byte[w * raster.getHeight() * bands];
        for (int y = 0; y < raster.getHeight(); y++) {
            raster.getPixels(0, y, w, 1, row);
            int offset = y * w * bands;
            for (int i = 0; i < row.length; i++) {
                out[offset + i] = (byte) row[i];
            }
        }
        return out;
    }
}
