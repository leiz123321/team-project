package view.stage;

import java.util.Arrays;

/**
 * One card in motion in one frame: dealt, turned or collected.
 *
 * <p>A moving card is not shaded from scratch. It is the settled sprite of
 * its slot (or the top of the deck as the room shows it: the plate with the
 * light of the standing apparitions on it) resampled through the homography
 * between where that sprite lies and where the card is now, and scaled by
 * how the key lamp lights the card there relative to where the sprite was
 * rendered. At the ends of a motion that is the sprite itself, so the
 * cross-fade into the settled sprite has nothing to hide. Under the card
 * lies the soft contact shadow of the 3D scene, which softens and fades as
 * the card lifts.
 *
 * <p>{@link #prepare} works out the samples of the exposure on the rendering
 * thread; the bands of rows are then drawn by the thread pool.
 */
final class MovingCard implements RenderPool.Bands {
    private static final int MATRIX = 9;
    private static final int EDGE = 3;
    private static final int EDGES = 4;
    private static final int QUAD = 8;
    private static final int CORNERS = 4;
    /** Values of a corner curve: the x, y of its three control points. */
    private static final int CURVE = 6;
    private static final int CURVE_STEPS = 6;
    private static final int MAX_LIGHTS = 32;
    private static final double EDGE_ON = 1e-3;
    private static final double TINY_AREA = 0.5;

    // Cross-fades between a moving card and the settled sprite, as fractions of the motion's duration.
    private static final double LEAVE_END = 0.12;
    private static final double ARRIVE_START = 0.80;
    private static final double RETURN_LEAVE_END = 0.10;
    private static final double RETURN_FADE_START = 0.85;
    /** Margin kept from the outline of the source sprite when a moving card is resampled from it, pixels. */
    private static final double SOURCE_MARGIN_PIXELS = 1.5;
    /** How far outside its outline a card lying on the deck may look into the plate, pixels. */
    private static final double DECK_OUTLINE_PIXELS = 1.0;
    /** Pixels kept around the top card of the deck in the patch a sliding card is resampled from. */
    private static final int DECK_PATCH_MARGIN = 4;

    // The contact shadow of scene.js (contactFragment, updateScene); not in the manifest.
    private static final double SHADOW_OFFSET_X = 0.0011;
    private static final double SHADOW_OFFSET_Z = 0.0006;
    private static final double SHADOW_LIFT_OFFSET_X = 0.12;
    private static final double SHADOW_LIFT_OFFSET_Z = 0.02;
    private static final double SHADOW_SOFT = 0.011;
    private static final double SHADOW_SOFT_PER_LIFT = 0.9;
    private static final double SHADOW_FADE_PER_LIFT_SQUARED = 30000;
    private static final double SHADOW_SEAM_INNER = -0.0004;
    private static final double SHADOW_SEAM_OUTER = 0.0030;
    private static final double SHADOW_SPREAD_INNER = -0.003;
    /** Optional key of the manifest: how strongly the settled sprites of the pack carry the contact shadow. */
    private static final String CONTACT_STRENGTH_KEY = "card.contact.strength";
    private static final double SHADOW_SEAM_WEIGHT = 0.58;
    private static final double SHADOW_SPREAD_WEIGHT = 0.30;
    private static final double SHADOW_CUTOFF = 0.002;
    private static final double SHADOW_MAX_REACH = 0.05;
    private static final double SHADOW_MARGIN = 0.004;

    private final StagePack pack;
    private final PhysicalLayer physical;
    private final MotionBlur blur;
    private final CardPath path;
    private final Lamp lamp;
    private final Camera camera;
    private final int width;
    private final int height;
    private final float[] plate;
    private final float[] linear;
    private final Patch deckPatch;
    private final double cardRadius;
    private final double[] pixelToGround = new double[MATRIX];
    private final double[] deckQuad = new double[QUAD];
    private final double deckLight;

    private final double[] pose = new double[CardPath.POSE];
    private final double[] earlier = new double[CardPath.POSE];
    private final double[] normal = new double[3];
    private final double[] quad = new double[QUAD];
    private final double[] quadEarlier = new double[QUAD];
    private final double[] point = new double[2];
    private final Homography squareToQuad = new Homography();
    private final Homography quadToSquare = new Homography();
    private final Homography sourceMap = new Homography();

    private int x0;
    private int y0;
    private int x1;
    private int y1;
    private int samples;
    private float sampleWeight;

    // Per sample: the body.
    private final boolean[] visible = new boolean[MotionBlur.MAX_SAMPLES];
    private final double[] edges = new double[MotionBlur.MAX_SAMPLES * EDGES * EDGE];
    private final double[] edgeSoftness = new double[MotionBlur.MAX_SAMPLES * EDGES];
    private final float[] thinness = new float[MotionBlur.MAX_SAMPLES];
    private final double[] cornerCurves = new double[MotionBlur.MAX_SAMPLES * CORNERS * CURVE];
    private final double[] toUv = new double[MotionBlur.MAX_SAMPLES * MATRIX];
    private final int[] bodyBox = new int[MotionBlur.MAX_SAMPLES * 4];
    private final Patch[] firstPatch = new Patch[MotionBlur.MAX_SAMPLES];
    private final Patch[] secondPatch = new Patch[MotionBlur.MAX_SAMPLES];
    private final double[] firstMap = new double[MotionBlur.MAX_SAMPLES * MATRIX];
    private final double[] secondMap = new double[MotionBlur.MAX_SAMPLES * MATRIX];
    private final float[] firstGain = new float[MotionBlur.MAX_SAMPLES];
    private final float[] secondGain = new float[MotionBlur.MAX_SAMPLES];
    private final double[] marginU = new double[MotionBlur.MAX_SAMPLES];
    private final double[] marginV = new double[MotionBlur.MAX_SAMPLES];
    private final double[] deckMargin = new double[MotionBlur.MAX_SAMPLES];
    private final double[] toUvEarlier = new double[MotionBlur.MAX_SAMPLES * MATRIX];
    private final boolean[] smears = new boolean[MotionBlur.MAX_SAMPLES];
    private final int[] taps = new int[MotionBlur.MAX_SAMPLES];

    // Per sample: the shadow on the felt.
    private final double[] shadowX = new double[MotionBlur.MAX_SAMPLES];
    private final double[] shadowZ = new double[MotionBlur.MAX_SAMPLES];
    private final double[] shadowCos = new double[MotionBlur.MAX_SAMPLES];
    private final double[] shadowSin = new double[MotionBlur.MAX_SAMPLES];
    private final double[] shadowHalfX = new double[MotionBlur.MAX_SAMPLES];
    private final double[] shadowSoft = new double[MotionBlur.MAX_SAMPLES];
    private final double[] shadowOpacity = new double[MotionBlur.MAX_SAMPLES];
    private final int[] shadowBox = new int[MotionBlur.MAX_SAMPLES * 4];

    // The settled sprites the motion leaves and arrives at, with the light spilled on them.
    private Sprite startSprite;
    private LitCard startCard;
    private float startWeight;
    private Sprite endSprite;
    private LitCard endCard;
    private float endWeight;
    private final Object[] lights = new Object[MAX_LIGHTS];
    private final float[] lightWeights = new float[MAX_LIGHTS];
    private int lightCount;
    /** Strength of the contact shadow at rest, so that a landing card meets the shadow of its settled sprite. */
    private final double contactStrength;

    MovingCard(StagePack pack, PhysicalLayer physical, MotionBlur blur) {
        this.pack = pack;
        this.physical = physical;
        this.blur = blur;
        this.path = new CardPath(pack);
        this.lamp = new Lamp(pack.manifest());
        this.camera = pack.camera();
        this.width = pack.width();
        this.height = pack.height();
        this.plate = pack.plate();
        this.linear = pack.linear8();
        this.cardRadius = pack.manifest().number("card.radius");
        this.contactStrength = pack.manifest().has(CONTACT_STRENGTH_KEY)
                ? pack.manifest().number(CONTACT_STRENGTH_KEY) : 1.0;
        this.camera.pixelToGround().copyTo(this.pixelToGround, 0);
        this.path.deckPose(this.pose);
        this.path.corners(this.pose, false, this.deckQuad);
        this.deckLight = this.lamp.irradianceUp(this.pose[CardPath.X], this.pose[CardPath.Y], this.pose[CardPath.Z]);
        this.deckPatch = newDeckPatch();
    }

    /** The rectangle of the frame around the top card of the deck, as a patch that {@link #lightDeck} fills. */
    private Patch newDeckPatch() {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int k = 0; k < QUAD; k += 2) {
            minX = Math.min(minX, this.deckQuad[k]);
            minY = Math.min(minY, this.deckQuad[k + 1]);
            maxX = Math.max(maxX, this.deckQuad[k]);
            maxY = Math.max(maxY, this.deckQuad[k + 1]);
        }
        int left = Math.max(0, (int) Math.floor(minX) - DECK_PATCH_MARGIN);
        int top = Math.max(0, (int) Math.floor(minY) - DECK_PATCH_MARGIN);
        int right = Math.min(this.width, (int) Math.ceil(maxX) + DECK_PATCH_MARGIN);
        int bottom = Math.min(this.height, (int) Math.ceil(maxY) + DECK_PATCH_MARGIN);
        return new Patch(left, top, right - left, bottom - top,
                new float[(right - left) * (bottom - top) * Patch.CHANNELS]);
    }

    /**
     * Fills the deck patch with the top of the deck as the room shows it in
     * this frame: the plate, and on it the light of the lamps of the standing
     * apparitions (step 1 of the painter's order). A card that leaves the
     * deck or comes back to it is then the deck's own top card, pixel for
     * pixel, whatever light lies on the deck.
     */
    private void lightDeck(SpillLamps spill) {
        Patch patch = this.deckPatch;
        float[] rgb = patch.rgb();
        int rowValues = Patch.CHANNELS * patch.width();
        for (int j = 0; j < patch.height(); j++) {
            System.arraycopy(this.plate, Patch.CHANNELS * ((patch.y() + j) * this.width + patch.x()),
                    rgb, j * rowValues, rowValues);
        }
        for (int lampSlot = 0; lampSlot < spill.count(); lampSlot++) {
            if (spill.strength(lampSlot) > 0) {
                addLamp(this.pack.lamp(lampSlot, spill.kind(lampSlot)), (float) spill.strength(lampSlot));
            }
        }
    }

    private void addLamp(LightLayer layer, float strength) {
        Patch patch = this.deckPatch;
        int left = Math.max(patch.x(), layer.x());
        int right = Math.min(patch.x() + patch.width(), layer.x() + layer.width());
        int top = Math.max(patch.y(), layer.y());
        int bottom = Math.min(patch.y() + patch.height(), layer.y() + layer.height());
        if (left >= right || top >= bottom) {
            return;
        }
        float[] rgb = patch.rgb();
        byte[] samples = layer.samples();
        for (int y = top; y < bottom; y++) {
            int s = LightLayer.CHANNELS * ((y - layer.y()) * layer.width() + left - layer.x());
            int d = Patch.CHANNELS * ((y - patch.y()) * patch.width() + left - patch.x());
            int end = d + Patch.CHANNELS * (right - left);
            for (; d < end; d++, s++) {
                rgb[d] += strength * this.linear[samples[s] & ColorMath.MAX_8];
            }
        }
    }

    /**
     * How far from the camera the card of a slot is at the frame time, for drawing moving things far to near.
     *
     * @param state the table state
     * @param slot the slot index
     * @return the world z of the card's centre
     */
    double depth(FrameState state, int slot) {
        double progress = MotionBlur.progress(state.clock(), state.motionStart(slot), state.motionDuration(slot));
        this.path.pose(this.pack.slot(slot), state.motion(slot), progress, this.pose);
        return this.pose[CardPath.Z];
    }

    /**
     * The number of bands the prepared card is drawn in.
     *
     * @return the band count
     */
    int bands() {
        return MotionBlur.bands(this.y0, this.y1);
    }

    /**
     * Marks the rectangle the prepared card is drawn into.
     *
     * @param touched receives the rectangle
     */
    void mark(TileMask touched) {
        touched.mark(this.x0, this.y0, this.x1 - this.x0, this.y1 - this.y0);
    }

    /** Works out the samples of a moving card; returns false if there is nothing to draw. */
    boolean prepare(FrameState state, int slot, SpillLamps spill) {
        SlotInfo info = this.pack.slot(slot);
        int motion = state.motion(slot);
        double time = state.clock();
        double start = state.motionStart(slot);
        double duration = state.motionDuration(slot);
        double progressNow = MotionBlur.progress(time, start, duration);
        String cardId = state.card(slot);
        boolean hasFace = this.pack.isFace(cardId);
        Patch down = this.pack.downPatch(slot);
        LitCard lit = hasFace && (motion == FrameState.MOTION_TURN_UP || motion == FrameState.MOTION_TURN_DOWN)
                ? this.physical.litCard(slot, cardId) : null;

        // The hand-over between the moving card and the settled sprites.
        this.startSprite = null;
        this.startCard = null;
        this.endSprite = null;
        this.endCard = null;
        this.startWeight = 0f;
        this.endWeight = 0f;
        double moving = 1;
        switch (motion) {
            case FrameState.MOTION_DEAL:
                this.endSprite = this.pack.slotDown(slot);
                this.endWeight = (float) arriving(progressNow);
                moving = 1 - this.endWeight;
                break;
            case FrameState.MOTION_TURN_UP:
                this.startSprite = this.pack.slotDown(slot);
                this.startWeight = (float) (1 - ColorMath.smooth(progressNow / LEAVE_END));
                this.endCard = lit;
                this.endWeight = lit == null ? 0f : (float) arriving(progressNow);
                moving = 1 - this.startWeight - this.endWeight;
                break;
            case FrameState.MOTION_TURN_DOWN:
                this.startCard = lit;
                this.startWeight = lit == null ? 0f : (float) (1 - ColorMath.smooth(progressNow / LEAVE_END));
                this.endSprite = this.pack.slotDown(slot);
                this.endWeight = (float) arriving(progressNow);
                moving = 1 - this.startWeight - this.endWeight;
                break;
            default:
                this.startSprite = this.pack.slotDown(slot);
                this.startWeight = (float) (1 - ColorMath.smooth(progressNow / RETURN_LEAVE_END));
                // At the deck the card lies exactly on the plate's top card and simply fades into it.
                moving = (1 - this.startWeight) * (1 - ColorMath.smooth(
                        (progressNow - RETURN_FADE_START) / (1 - RETURN_FADE_START)));
                break;
        }
        collectLights(slot, spill);
        if (motion == FrameState.MOTION_DEAL || motion == FrameState.MOTION_RETURN) {
            lightDeck(spill);
        }

        // How far the card travels during the exposure decides the number of samples.
        double before = MotionBlur.progress(time - MotionBlur.SHUTTER_SECONDS, start, duration);
        this.path.pose(info, motion, progressNow, this.pose);
        this.path.pose(info, motion, before, this.earlier);
        this.path.corners(this.pose, true, this.quad);
        this.path.corners(this.earlier, true, this.quadEarlier);
        double travel = 0;
        for (int i = 0; i < QUAD; i += 2) {
            travel = Math.max(travel, Math.hypot(this.quad[i] - this.quadEarlier[i],
                    this.quad[i + 1] - this.quadEarlier[i + 1]));
        }
        this.samples = moving <= 0 ? 0 : MotionBlur.sampleCount(travel);
        this.sampleWeight = this.samples == 0 ? 0f : (float) (moving / this.samples);

        this.x0 = this.width;
        this.y0 = this.height;
        this.x1 = 0;
        this.y1 = 0;
        double restY = info.centre()[1];
        double slotLight = this.lamp.irradianceUp(info.centre()[0], restY, info.centre()[2]);
        double slice = MotionBlur.SHUTTER_SECONDS / Math.max(1, this.samples);
        for (int i = 0; i < this.samples; i++) {
            double at = time - slice * (i + 0.5);
            // Where the card was one slice earlier: each edge is softened over the way it travels in a slice.
            this.path.pose(info, motion, MotionBlur.progress(at - slice, start, duration), this.earlier);
            double eased = this.path.pose(info, motion, MotionBlur.progress(at, start, duration),
                    this.pose);
            prepareBody(i, info, motion, eased, down, lit, slotLight);
            prepareShadow(i, motion, eased, restY);
        }
        include(this.startSprite);
        include(this.endSprite);
        include(this.startCard);
        include(this.endCard);
        for (int i = 0; i < this.lightCount; i++) {
            includeLight(this.lights[i]);
        }
        this.x0 = Math.max(0, this.x0);
        this.y0 = Math.max(0, this.y0);
        this.x1 = Math.min(this.width, this.x1);
        this.y1 = Math.min(this.height, this.y1);
        return this.x1 > this.x0 && this.y1 > this.y0;
    }

    private double arriving(double progress) {
        return ColorMath.smooth((progress - ARRIVE_START) / (1 - ARRIVE_START));
    }

    /** The light the standing apparitions spill on the settled sprites, weighted like those sprites. */
    private void collectLights(int slot, SpillLamps spill) {
        this.lightCount = 0;
        for (int lampSlot = 0; lampSlot < spill.count(); lampSlot++) {
            if (spill.strength(lampSlot) <= 0) {
                continue;
            }
            float strength = (float) spill.strength(lampSlot);
            int kind = spill.kind(lampSlot);
            if (this.startSprite != null || this.endSprite != null) {
                float weight = this.startSprite != null ? this.startWeight : this.endWeight;
                addLightSource(this.pack.slotSpillDown(slot, lampSlot, kind), strength * weight);
            }
            if (this.startCard != null) {
                addLightSource(this.startCard.spill(lampSlot, kind), strength * this.startWeight);
            }
            if (this.endCard != null) {
                addLightSource(this.endCard.spill(lampSlot, kind), strength * this.endWeight);
            }
        }
    }

    private void addLightSource(Object light, float weight) {
        if (light != null && weight > 0f && this.lightCount < MAX_LIGHTS) {
            this.lights[this.lightCount] = light;
            this.lightWeights[this.lightCount] = weight;
            this.lightCount++;
        }
    }

    /** The body of one sample: which side is seen, where it is on screen, and what it is resampled from. */
    private void prepareBody(int i, SlotInfo info, int motion, double eased, Patch down, LitCard lit,
                             double slotLight) {
        double[] pose = this.pose;
        double[] quad = this.quad;
        CardPath path = this.path;
        path.faceNormal(pose, this.normal);
        double facing = path.facing(pose, this.normal);
        boolean face = facing > 0;
        path.corners(pose, face, quad);
        double area = 0;
        for (int k = 0; k < QUAD; k += 2) {
            int next = (k + 2) % QUAD;
            area += quad[k] * quad[next + 1] - quad[next] * quad[k + 1];
        }
        area /= 2;
        this.visible[i] = Math.abs(facing) > EDGE_ON && Math.abs(area) > TINY_AREA && (!face || lit != null);
        int box = 4 * i;
        if (!this.visible[i]) {
            this.bodyBox[box] = 0;
            this.bodyBox[box + 1] = 0;
            this.bodyBox[box + 2] = 0;
            this.bodyBox[box + 3] = 0;
            return;
        }
        // Edge functions: the signed distance from each side of the quad, positive inside, in units of the
        // edge's softness. A still edge is one pixel soft; a moving one is as soft as the distance it travels
        // during this sample's slice of the exposure, which is the exact time average of a moving edge.
        path.corners(this.earlier, face, this.quadEarlier);
        double[] before = this.quadEarlier;
        double orientation = area > 0 ? 1 : -1;
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double softest = 1;
        double longest = 0;
        for (int k = 0; k < EDGES; k++) {
            double ax = quad[2 * k];
            double ay = quad[2 * k + 1];
            double bx = quad[(2 * k + 2) % QUAD];
            double by = quad[(2 * k + 3) % QUAD];
            double length = Math.hypot(bx - ax, by - ay);
            longest = Math.max(longest, length);
            double nx = -(by - ay) / length * orientation;
            double ny = (bx - ax) / length * orientation;
            double travelA = Math.abs(nx * (before[2 * k] - ax) + ny * (before[2 * k + 1] - ay));
            double travelB = Math.abs(nx * (before[(2 * k + 2) % QUAD] - bx) + ny * (before[(2 * k + 3) % QUAD] - by));
            double softness = Math.max(1, Math.max(travelA, travelB));
            int e = (i * EDGES + k) * EDGE;
            this.edges[e] = nx / softness;
            this.edges[e + 1] = ny / softness;
            this.edges[e + 2] = -(nx * ax + ny * ay) / softness;
            this.edgeSoftness[i * EDGES + k] = softness;
            softest = Math.max(softest, softness);
            minX = Math.min(minX, ax);
            minY = Math.min(minY, ay);
            maxX = Math.max(maxX, ax);
            maxY = Math.max(maxY, ay);
        }
        // A card seen almost edge-on is a sliver thinner than a pixel: it covers a pixel by its thickness, and
        // fades out as it turns through the line of sight instead of vanishing at once.
        this.thinness[i] = (float) Math.min(1, Math.abs(area) / longest);
        double pad = 1 + softest / 2;
        this.bodyBox[box] = (int) Math.floor(minX - pad);
        this.bodyBox[box + 1] = (int) Math.floor(minY - pad);
        this.bodyBox[box + 2] = (int) Math.ceil(maxX + pad);
        this.bodyBox[box + 3] = (int) Math.ceil(maxY + pad);
        grow(this.bodyBox, box);

        this.squareToQuad.setSquareToQuad(quad);
        this.quadToSquare.setInverseOf(this.squareToQuad);
        this.quadToSquare.copyTo(this.toUv, i * MATRIX);
        prepareCorners(i, quad);

        // How the artwork travels under each pixel during the slice: where the card was a slice earlier, the
        // pixel saw another point of it. A card that turns moves most at its far edge, so this is worked out
        // per pixel, from the two poses, and not from the travel of the card's middle.
        double areaEarlier = 0;
        double travel = 0;
        for (int k = 0; k < QUAD; k += 2) {
            int next = (k + 2) % QUAD;
            areaEarlier += before[k] * before[next + 1] - before[next] * before[k + 1];
            travel = Math.max(travel, Math.hypot(quad[k] - before[k], quad[k + 1] - before[k + 1]));
        }
        areaEarlier /= 2;
        // A slice earlier the card must have shown the same side, and not have been edge-on.
        this.smears[i] = travel > 0 && areaEarlier * area > 0 && Math.abs(areaEarlier) > TINY_AREA;
        this.taps[i] = this.smears[i] ? MotionBlur.tapCount(travel, this.samples) : 1;
        if (this.smears[i]) {
            this.squareToQuad.setSquareToQuad(before);
            this.quadToSquare.setInverseOf(this.squareToQuad);
            this.quadToSquare.copyTo(this.toUvEarlier, i * MATRIX);
        }

        // How the lamp lights the visible side here, relative to where the source sprites were rendered.
        double[] normal = this.normal;
        double sign = face ? 1 : -1;
        double light = this.lamp.irradiance(pose[CardPath.X], pose[CardPath.Y], pose[CardPath.Z],
                sign * normal[0], sign * normal[1], sign * normal[2]);
        double sourceWidth;
        double sourceHeight;
        if (face) {
            this.firstPatch[i] = lit.patch();
            source(info.corners(), this.firstMap, i);
            this.firstGain[i] = (float) (light / slotLight);
            this.secondPatch[i] = null;
            this.secondGain[i] = 0f;
            sourceWidth = info.bounds()[2];
            sourceHeight = info.bounds()[3];
        }
        else {
            // A sliding card is the slot's face-down sprite near its slot and the plate's top card near the deck.
            double deckShare = motion == FrameState.MOTION_DEAL ? 1 - eased
                    : motion == FrameState.MOTION_RETURN ? eased : 0;
            this.firstPatch[i] = down;
            source(info.cornersDown(), this.firstMap, i);
            this.firstGain[i] = (float) ((1 - deckShare) * light / slotLight);
            this.secondPatch[i] = deckShare > 0 ? this.deckPatch : null;
            this.secondGain[i] = (float) (deckShare * light / this.deckLight);
            if (deckShare > 0) {
                source(this.deckQuad, this.secondMap, i);
            }
            // On the deck the card is the plate's top card pixel for pixel, its soft outline included:
            // there the margin is negative, so that the outline pixels look up themselves.
            this.deckMargin[i] = (1 - deckShare) - deckShare * DECK_OUTLINE_PIXELS / SOURCE_MARGIN_PIXELS;
            sourceWidth = info.bounds()[2];
            sourceHeight = info.bounds()[3];
        }
        this.marginU[i] = SOURCE_MARGIN_PIXELS / sourceWidth;
        this.marginV[i] = SOURCE_MARGIN_PIXELS / sourceHeight;
    }

    /**
     * The rounded corners of one sample as they appear in the frame. Each
     * corner of the runtime's card is a quadratic curve that leaves the two
     * edges one corner radius from the corner, with the corner as control
     * point; over the few pixels of a corner the perspective does not bend
     * it, so its image is the same curve through the projected points.
     */
    private void prepareCorners(int i, double[] quad) {
        double alongU = this.cardRadius / this.path.cardWidth();
        double alongV = this.cardRadius / this.path.cardHeight();
        for (int corner = 0; corner < CORNERS; corner++) {
            double u = corner == 1 || corner == 2 ? 1 : 0;
            double v = corner >= 2 ? 1 : 0;
            int c = (i * CORNERS + corner) * CURVE;
            // From the edge of constant v, through the corner as control point, to the edge of constant u.
            this.squareToQuad.map(u == 0 ? alongU : 1 - alongU, v, this.point);
            this.cornerCurves[c] = this.point[0];
            this.cornerCurves[c + 1] = this.point[1];
            this.cornerCurves[c + 2] = quad[2 * corner];
            this.cornerCurves[c + 3] = quad[2 * corner + 1];
            this.squareToQuad.map(u, v == 0 ? alongV : 1 - alongV, this.point);
            this.cornerCurves[c + 4] = this.point[0];
            this.cornerCurves[c + 5] = this.point[1];
        }
    }

    /** Stores the map from texture uv to the pixels of a source sprite. */
    private void source(double[] corners, double[] maps, int i) {
        this.sourceMap.setSquareToQuad(corners);
        this.sourceMap.copyTo(maps, i * MATRIX);
    }

    /** The contact shadow of one sample, as scene.js lays it: it softens and fades as the card lifts. */
    private void prepareShadow(int i, int motion, double eased, double restY) {
        double[] pose = this.pose;
        CardPath path = this.path;
        double lift = Math.max(0, pose[CardPath.Y] - restY);
        double opacity = this.contactStrength / (1 + lift * lift * SHADOW_FADE_PER_LIFT_SQUARED);
        if (motion == FrameState.MOTION_DEAL || motion == FrameState.MOTION_RETURN) {
            // Over the deck the card's shadow falls on the deck, which the plate already shows.
            double away = Math.hypot(pose[CardPath.X] - path.deckX(), pose[CardPath.Z] - path.deckZ());
            opacity *= ColorMath.smooth(away / path.cardHeight());
        }
        double soft = SHADOW_SOFT + lift * SHADOW_SOFT_PER_LIFT;
        double halfX = path.cardWidth() / 2 * Math.abs(Math.cos(pose[CardPath.ROLL]));
        double halfZ = path.cardHeight() / 2;
        double centreX = pose[CardPath.X] + SHADOW_OFFSET_X + lift * SHADOW_LIFT_OFFSET_X;
        double centreZ = pose[CardPath.Z] + SHADOW_OFFSET_Z + lift * SHADOW_LIFT_OFFSET_Z;
        double cos = Math.cos(pose[CardPath.YAW]);
        double sin = Math.sin(pose[CardPath.YAW]);
        this.shadowX[i] = centreX;
        this.shadowZ[i] = centreZ;
        this.shadowCos[i] = cos;
        this.shadowSin[i] = sin;
        this.shadowHalfX[i] = Math.max(halfX, this.cardRadius);
        this.shadowSoft[i] = soft;
        this.shadowOpacity[i] = opacity;
        int box = 4 * i;
        if (opacity * (SHADOW_SEAM_WEIGHT + SHADOW_SPREAD_WEIGHT) < SHADOW_CUTOFF) {
            this.shadowOpacity[i] = 0;
            this.shadowBox[box] = 0;
            this.shadowBox[box + 1] = 0;
            this.shadowBox[box + 2] = 0;
            this.shadowBox[box + 3] = 0;
            return;
        }
        double reach = Math.min(soft, SHADOW_MAX_REACH) + SHADOW_MARGIN;
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (int corner = 0; corner < 4; corner++) {
            double localX = (corner == 1 || corner == 2 ? 1 : -1) * (this.shadowHalfX[i] + reach);
            double localZ = (corner >= 2 ? 1 : -1) * (halfZ + reach);
            double worldX = centreX + localX * cos + localZ * sin;
            double worldZ = centreZ - localX * sin + localZ * cos;
            this.camera.project(worldX, 0, worldZ, this.point);
            minX = Math.min(minX, this.point[0]);
            minY = Math.min(minY, this.point[1]);
            maxX = Math.max(maxX, this.point[0]);
            maxY = Math.max(maxY, this.point[1]);
        }
        this.shadowBox[box] = (int) Math.floor(minX);
        this.shadowBox[box + 1] = (int) Math.floor(minY);
        this.shadowBox[box + 2] = (int) Math.ceil(maxX);
        this.shadowBox[box + 3] = (int) Math.ceil(maxY);
        grow(this.shadowBox, box);
    }

    private void grow(int[] boxes, int box) {
        this.x0 = Math.min(this.x0, boxes[box]);
        this.y0 = Math.min(this.y0, boxes[box + 1]);
        this.x1 = Math.max(this.x1, boxes[box + 2]);
        this.y1 = Math.max(this.y1, boxes[box + 3]);
    }

    private void include(Sprite sprite) {
        if (sprite != null) {
            include(sprite.x(), sprite.y(), sprite.width(), sprite.height());
        }
    }

    private void include(LitCard lit) {
        if (lit != null) {
            include(lit.x(), lit.y(), lit.width(), lit.height());
        }
    }

    private void includeLight(Object light) {
        if (light instanceof LightLayer) {
            LightLayer layer = (LightLayer) light;
            include(layer.x(), layer.y(), layer.width(), layer.height());
        }
        else {
            Patch patch = (Patch) light;
            include(patch.x(), patch.y(), patch.width(), patch.height());
        }
    }

    private void include(int x, int y, int w, int h) {
        this.x0 = Math.min(this.x0, x);
        this.y0 = Math.min(this.y0, y);
        this.x1 = Math.max(this.x1, x + w);
        this.y1 = Math.max(this.y1, y + h);
    }

    /** Drops the references to sprites so that a finished frame does not keep them alive. */
    void release() {
        for (int i = 0; i < MotionBlur.MAX_SAMPLES; i++) {
            this.firstPatch[i] = null;
            this.secondPatch[i] = null;
        }
        for (int i = 0; i < MAX_LIGHTS; i++) {
            this.lights[i] = null;
        }
        this.startSprite = null;
        this.startCard = null;
        this.endSprite = null;
        this.endCard = null;
    }

    @Override
    public void run(int band) {
        float[] acc = this.blur.row();
        int from = this.y0 + band * MotionBlur.BAND_ROWS;
        int to = Math.min(this.y1, from + MotionBlur.BAND_ROWS);
        int values = MotionBlur.RGBA * (this.x1 - this.x0);
        for (int y = from; y < to; y++) {
            Arrays.fill(acc, 0, values, 0f);
            for (int i = 0; i < this.samples; i++) {
                sampleRow(acc, i, y);
            }
            this.blur.addSprite(acc, this.startSprite, this.startWeight, y, this.x0, this.x1);
            this.blur.addSprite(acc, this.endSprite, this.endWeight, y, this.x0, this.x1);
            this.blur.addCard(acc, this.startCard, this.startWeight, y, this.x0, this.x1);
            this.blur.addCard(acc, this.endCard, this.endWeight, y, this.x0, this.x1);
            for (int i = 0; i < this.lightCount; i++) {
                this.blur.addLight(acc, this.lights[i], this.lightWeights[i], y, this.x0, this.x1);
            }
            this.blur.composite(acc, y, this.x0, this.x1);
        }
    }

    /** Accumulates one sample of the card (body over shadow) into one row. */
    private void sampleRow(float[] acc, int i, int y) {
        int box = 4 * i;
        boolean bodyRow = this.visible[i] && y >= this.bodyBox[box + 1] && y < this.bodyBox[box + 3];
        boolean shadowRow = this.shadowOpacity[i] > 0 && y >= this.shadowBox[box + 1] && y < this.shadowBox[box + 3];
        if (!bodyRow && !shadowRow) {
            return;
        }
        int left = this.width;
        int right = 0;
        if (bodyRow) {
            left = Math.min(left, this.bodyBox[box]);
            right = Math.max(right, this.bodyBox[box + 2]);
        }
        if (shadowRow) {
            left = Math.min(left, this.shadowBox[box]);
            right = Math.max(right, this.shadowBox[box + 2]);
        }
        left = Math.max(left, this.x0);
        right = Math.min(right, this.x1);
        int bodyLeft = this.bodyBox[box];
        int bodyRight = this.bodyBox[box + 2];
        int shadowLeft = this.shadowBox[box];
        int shadowRight = this.shadowBox[box + 2];
        float weight = this.sampleWeight;
        double py = y + MotionBlur.HALF;
        float[] colour = this.blur.colour();
        for (int x = left; x < right; x++) {
            double px = x + MotionBlur.HALF;
            float cover = 0f;
            if (bodyRow && x >= bodyLeft && x < bodyRight) {
                cover = body(i, px, py, MotionBlur.dither(x, y, i), colour);
            }
            float shade = 0f;
            if (cover < 1f && shadowRow && x >= shadowLeft && x < shadowRight) {
                shade = shadow(i, px, py);
            }
            if (cover <= 0f && shade <= 0f) {
                continue;
            }
            int a = MotionBlur.RGBA * (x - this.x0);
            float share = weight * cover;
            acc[a] += share * colour[0];
            acc[a + 1] += share * colour[1];
            acc[a + 2] += share * colour[2];
            acc[a + 3] += weight * (cover + (1f - cover) * shade);
        }
    }

    /**
     * Coverage and colour of the card body at a pixel centre for one
     * sample. The outline is softened analytically by the edge
     * functions; the artwork inside is looked up at a few moments of the
     * sample's slice of the exposure, about a pixel apart and shifted by
     * the pixel's own dither, so that it smears along the way it travels
     * under this pixel.
     */
    private float body(int i, double px, double py, float moment, float[] colour) {
        double cover = 1;
        int e = i * EDGES * EDGE;
        for (int k = 0; k < EDGES; k++, e += EDGE) {
            double distance = this.edges[e] * px + this.edges[e + 1] * py + this.edges[e + 2] + MotionBlur.HALF;
            if (distance <= 0) {
                return 0f;
            }
            cover = Math.min(cover, distance);
        }
        int m = i * MATRIX;
        double w = this.toUv[m + 6] * px + this.toUv[m + 7] * py + this.toUv[m + 8];
        double u = (this.toUv[m] * px + this.toUv[m + 1] * py + this.toUv[m + 2]) / w;
        double v = (this.toUv[m + 3] * px + this.toUv[m + 4] * py + this.toUv[m + 5]) / w;
        cover = Math.min(cover, corner(i, px, py, u, v));
        if (cover <= 0) {
            return 0f;
        }
        // How far the texture coordinate under this pixel moves during the slice.
        double travelU = 0;
        double travelV = 0;
        if (this.smears[i]) {
            double[] earlier = this.toUvEarlier;
            double we = earlier[m + 6] * px + earlier[m + 7] * py + earlier[m + 8];
            travelU = clampTravel(u - (earlier[m] * px + earlier[m + 1] * py + earlier[m + 2]) / we);
            travelV = clampTravel(v - (earlier[m + 3] * px + earlier[m + 4] * py + earlier[m + 5]) / we);
        }
        boolean travels = travelU != 0 || travelV != 0;
        double centreU = u;
        double centreV = v;
        int taps = this.taps[i];
        float firstGain = this.firstGain[i] / taps;
        float secondGain = this.secondGain[i] / taps;
        double marginU = this.marginU[i];
        double marginV = this.marginV[i];
        double deckMarginU = marginU * this.deckMargin[i];
        double deckMarginV = marginV * this.deckMargin[i];
        colour[0] = 0f;
        colour[1] = 0f;
        colour[2] = 0f;
        for (int tap = 0; tap < taps; tap++) {
            if (travels) {
                double at = MotionBlur.tapMoment(tap, taps, moment);
                u = centreU + at * travelU;
                v = centreV + at * travelV;
            }
            if (firstGain > 0f) {
                sample(this.firstPatch[i], this.firstMap, m, Math.max(marginU, Math.min(1 - marginU, u)),
                        Math.max(marginV, Math.min(1 - marginV, v)), firstGain, colour);
            }
            if (this.secondPatch[i] != null) {
                sample(this.secondPatch[i], this.secondMap, m, Math.max(deckMarginU, Math.min(1 - deckMarginU, u)),
                        Math.max(deckMarginV, Math.min(1 - deckMarginV, v)), secondGain, colour);
            }
        }
        return (float) cover * this.thinness[i];
    }

    /** Keeps the travel of a texture coordinate finite where the earlier pose maps a pixel far off the card. */
    private static double clampTravel(double travel) {
        // Not-a-number (a pixel on the horizon of the earlier pose) counts as no travel.
        return travel > -1 && travel < 1 ? travel : travel >= 1 ? 1 : travel <= -1 ? -1 : 0;
    }

    /**
     * Coverage at the rounded corners of the card. The corners of the
     * runtime's card are quadratic curves: a point at distances a and b
     * from the two nearest edges is on the card if
     * sqrt(a / r) + sqrt(b / r) >= 1. Within a corner the coverage is the
     * distance of the pixel centre from that curve as it appears in the
     * frame, softened like the two edges the curve joins, so that it meets
     * the coverage of the straight edges without a step.
     */
    private double corner(int i, double px, double py, double u, double v) {
        double radius = this.cardRadius;
        double a = this.path.cardWidth() * (0.5 - Math.abs(u - 0.5));
        double b = this.path.cardHeight() * (0.5 - Math.abs(v - 0.5));
        if (a >= radius || b >= radius) {
            return 1;
        }
        boolean left = u < 0.5;
        boolean low = v < 0.5;
        int corner = low ? (left ? 0 : 1) : (left ? 3 : 2);
        int c = (i * CORNERS + corner) * CURVE;
        double[] curve = this.cornerCurves;
        // The control points relative to the pixel: the curve runs from the edge of constant v to that of constant u.
        double x0 = curve[c] - px;
        double y0 = curve[c + 1] - py;
        double x1 = curve[c + 2] - px;
        double y1 = curve[c + 3] - py;
        double x2 = curve[c + 4] - px;
        double y2 = curve[c + 5] - py;
        double bendX = x0 - 2 * x1 + x2;
        double bendY = y0 - 2 * y1 + y2;
        // The nearest point of the curve, by Newton's method from where the point would be on the curve itself.
        double rootA = Math.sqrt(Math.max(0, a) / radius);
        double rootB = Math.sqrt(Math.max(0, b) / radius);
        double t = rootA + rootB > 0 ? rootB / (rootA + rootB) : 0.5;
        double nearX = 0;
        double nearY = 0;
        double tangentX = 0;
        double tangentY = 0;
        for (int step = 0; step <= CURVE_STEPS; step++) {
            double s = 1 - t;
            nearX = s * s * x0 + 2 * s * t * x1 + t * t * x2;
            nearY = s * s * y0 + 2 * s * t * y1 + t * t * y2;
            tangentX = 2 * (s * (x1 - x0) + t * (x2 - x1));
            tangentY = 2 * (s * (y1 - y0) + t * (y2 - y1));
            double slope = tangentX * tangentX + tangentY * tangentY + 2 * (nearX * bendX + nearY * bendY);
            if (step == CURVE_STEPS || slope <= 0) {
                break;
            }
            t = ColorMath.clamp01(t - (nearX * tangentX + nearY * tangentY) / slope);
        }
        // The card lies on the side of the tangent on which the point opposite the corner lies.
        double pixelSide = tangentY * nearX - tangentX * nearY;
        double cardSide = tangentX * (y0 + y2 - y1 - nearY) - tangentY * (x0 + x2 - x1 - nearX);
        double distance = Math.hypot(nearX, nearY);
        if (pixelSide * cardSide < 0) {
            distance = -distance;
        }
        double softness = ColorMath.mix(this.edgeSoftness[i * EDGES + (low ? 0 : 2)],
                this.edgeSoftness[i * EDGES + (left ? 3 : 1)], t);
        return ColorMath.clamp01(0.5 + distance / softness);
    }

    /** Adds a bilinear sample of a source patch at a texture coordinate, scaled by a gain. */
    private void sample(Patch patch, double[] maps, int m, double u, double v, float gain, float[] colour) {
        double w = maps[m + 6] * u + maps[m + 7] * v + maps[m + 8];
        double sx = (maps[m] * u + maps[m + 1] * v + maps[m + 2]) / w - 0.5 - patch.x();
        double sy = (maps[m + 3] * u + maps[m + 4] * v + maps[m + 5]) / w - 0.5 - patch.y();
        int maxX = patch.width() - 1;
        int maxY = patch.height() - 1;
        sx = Math.max(0, Math.min(maxX, sx));
        sy = Math.max(0, Math.min(maxY, sy));
        int ix = (int) sx;
        int iy = (int) sy;
        int ix1 = Math.min(maxX, ix + 1);
        int iy1 = Math.min(maxY, iy + 1);
        float fx = (float) (sx - ix);
        float fy = (float) (sy - iy);
        float[] rgb = patch.rgb();
        int a = Patch.CHANNELS * (iy * patch.width() + ix);
        int b = Patch.CHANNELS * (iy * patch.width() + ix1);
        int c = Patch.CHANNELS * (iy1 * patch.width() + ix);
        int d = Patch.CHANNELS * (iy1 * patch.width() + ix1);
        float wa = (1f - fx) * (1f - fy) * gain;
        float wb = fx * (1f - fy) * gain;
        float wc = (1f - fx) * fy * gain;
        float wd = fx * fy * gain;
        colour[0] += wa * rgb[a] + wb * rgb[b] + wc * rgb[c] + wd * rgb[d];
        colour[1] += wa * rgb[a + 1] + wb * rgb[b + 1] + wc * rgb[c + 1] + wd * rgb[d + 1];
        colour[2] += wa * rgb[a + 2] + wb * rgb[b + 2] + wc * rgb[c + 2] + wd * rgb[d + 2];
    }

    /** Opacity of the contact shadow at a pixel centre for one sample. */
    private float shadow(int i, double px, double py) {
        double[] g = this.pixelToGround;
        double w = g[6] * px + g[7] * py + g[8];
        double dx = (g[0] * px + g[1] * py + g[2]) / w - this.shadowX[i];
        double dz = (g[3] * px + g[4] * py + g[5]) / w - this.shadowZ[i];
        double localX = dx * this.shadowCos[i] - dz * this.shadowSin[i];
        double localZ = dx * this.shadowSin[i] + dz * this.shadowCos[i];
        double radius = this.cardRadius;
        double qx = Math.abs(localX) - this.shadowHalfX[i] + radius;
        double qz = Math.abs(localZ) - this.path.cardHeight() / 2 + radius;
        double outside = Math.hypot(Math.max(qx, 0), Math.max(qz, 0));
        double distance = outside + Math.min(Math.max(qx, qz), 0) - radius;
        double seam = 1 - ColorMath.smoothstep(SHADOW_SEAM_INNER, SHADOW_SEAM_OUTER, distance);
        double spread = 1 - ColorMath.smoothstep(SHADOW_SPREAD_INNER, this.shadowSoft[i], distance);
        double alpha = (seam * SHADOW_SEAM_WEIGHT + spread * spread * SHADOW_SPREAD_WEIGHT) * this.shadowOpacity[i];
        return alpha < SHADOW_CUTOFF ? 0f : (float) alpha;
    }
}
