package view.stage;

/**
 * Where a card is while it moves: its pose (centre, rotation about the
 * vertical axis, roll about its long axis) as a function of how far a motion
 * has progressed, and the geometry that follows from a pose.
 *
 * <p>The motions follow {@code updateScene} of the 3D project (a dealt card
 * rises a few millimetres and swings a little; a turning card rolls about
 * its long axis and lifts by half its width) but with asymmetric easing: a
 * quick start and a long settle, the way paper moves.
 *
 * <p>Card frame, as in the 3D project: x across the card, y out of its face,
 * z from the top of the face toward its bottom; world = centre + Ry(yaw) *
 * Rz(roll) * local. A roll of 0 is face up, pi is face down.
 */
final class CardPath {
    /** Values of a pose: centre x, y, z, yaw, roll. */
    static final int POSE = 5;
    static final int X = 0;
    static final int Y = 1;
    static final int Z = 2;
    static final int YAW = 3;
    static final int ROLL = 4;

    /** How high a sliding card rises above the straight line between its ends, metres (updateScene). */
    private static final double SLIDE_ARC = 0.009;
    /** How far a sliding card swings about the vertical axis on its way, radians (updateScene). */
    private static final double SLIDE_SWING = 0.16;
    /** Clearance between the low edge of a turning card and the cloth, metres (updateScene). */
    private static final double TURN_CLEARANCE = 0.001;
    /** Pitch of the cards in the deck, metres: its top lies deck.cards times this above the felt (manifest comment). */
    private static final double DECK_PITCH = 0.00075;
    /**
     * The cards of the deck are each turned a hair, sin(i) * 0.006 radians for
     * card i (scene.js, createDeck). Not in the manifest.
     */
    private static final double DECK_YAW_SPREAD = 0.006;

    private static final double DEAL_ATTACK = 1.0;
    private static final double DEAL_SETTLE = 3.4;
    private static final double RETURN_ATTACK = 1.8;
    private static final double RETURN_SETTLE = 3.0;
    private static final double TURN_ATTACK = 2.0;
    private static final double TURN_SETTLE = 3.6;
    private static final double HALF = 0.5;

    private final double cardWidth;
    private final double cardHeight;
    private final double cardThickness;
    private final double deckX;
    private final double deckY;
    private final double deckZ;
    private final double deckYaw;
    private final Camera camera;
    private final double[] scratch = new double[2];

    CardPath(StagePack pack) {
        Manifest manifest = pack.manifest();
        this.cardWidth = manifest.number("card.width");
        this.cardHeight = manifest.number("card.height");
        this.cardThickness = manifest.number("card.thickness");
        double[] deck = manifest.numbers("deck.position", 2);
        int deckCards = manifest.integer("deck.cards");
        this.deckX = deck[0];
        this.deckZ = deck[1];
        // The centre of the top card: its upper side is the top of the deck.
        this.deckY = deckCards * DECK_PITCH - this.cardThickness / 2;
        this.deckYaw = Math.sin(deckCards - 1) * DECK_YAW_SPREAD;
        this.camera = pack.camera();
    }

    /**
     * The pose of the top card of the deck.
     *
     * @param pose receives the pose
     */
    void deckPose(double[] pose) {
        pose[X] = this.deckX;
        pose[Y] = this.deckY;
        pose[Z] = this.deckZ;
        pose[YAW] = this.deckYaw;
        pose[ROLL] = Math.PI;
    }

    /**
     * The pose of a card lying in its slot.
     *
     * @param slot the slot
     * @param faceUp whether it lies face up
     * @param pose receives the pose
     */
    void restPose(SlotInfo slot, boolean faceUp, double[] pose) {
        double[] centre = slot.centre();
        pose[X] = centre[0];
        pose[Y] = centre[1];
        pose[Z] = centre[2];
        pose[YAW] = slot.cardYaw();
        pose[ROLL] = faceUp ? 0 : Math.PI;
    }

    /**
     * The pose of a moving card.
     *
     * @param slot the slot the motion belongs to
     * @param motion one of the {@code MOTION_} constants of {@link FrameState}
     * @param progress the fraction of the motion's duration that has passed; clamped to 0..1
     * @param pose receives the pose
     * @return how far the card has travelled, 0..1 (the eased progress)
     */
    double pose(SlotInfo slot, int motion, double progress, double[] pose) {
        double[] centre = slot.centre();
        double eased;
        switch (motion) {
            case FrameState.MOTION_DEAL:
                eased = Easing.settle(progress, DEAL_ATTACK, DEAL_SETTLE);
                slide(centre, slot.cardYaw(), 1 - eased, pose);
                break;
            case FrameState.MOTION_RETURN:
                eased = Easing.settle(progress, RETURN_ATTACK, RETURN_SETTLE);
                slide(centre, slot.cardYaw(), eased, pose);
                break;
            case FrameState.MOTION_TURN_UP:
                eased = Easing.settle(progress, TURN_ATTACK, TURN_SETTLE);
                turn(centre, slot.cardYaw(), Math.PI * (1 - eased), pose);
                break;
            case FrameState.MOTION_TURN_DOWN:
                eased = Easing.settle(progress, TURN_ATTACK, TURN_SETTLE);
                turn(centre, slot.cardYaw(), Math.PI * eased, pose);
                break;
            default:
                eased = 1;
                restPose(slot, true, pose);
                break;
        }
        return eased;
    }

    /** A face-down card somewhere between its slot (toDeck = 0) and the top of the deck (toDeck = 1). */
    private void slide(double[] centre, double cardYaw, double toDeck, double[] pose) {
        double arc = Math.sin(Math.PI * toDeck);
        pose[X] = ColorMath.mix(centre[0], this.deckX, toDeck);
        pose[Y] = ColorMath.mix(centre[1], this.deckY, toDeck) + SLIDE_ARC * arc;
        pose[Z] = ColorMath.mix(centre[2], this.deckZ, toDeck);
        pose[YAW] = ColorMath.mix(cardYaw, this.deckYaw, toDeck) + SLIDE_SWING * arc;
        pose[ROLL] = Math.PI;
    }

    /** A card rolled about its long axis in its slot; it lifts so that its low edge clears the cloth. */
    private void turn(double[] centre, double cardYaw, double roll, double[] pose) {
        pose[X] = centre[0];
        pose[Y] = centre[1] + Math.sin(roll) * (this.cardWidth / 2 + TURN_CLEARANCE);
        pose[Z] = centre[2];
        pose[YAW] = cardYaw;
        pose[ROLL] = roll;
    }

    /**
     * The unit normal of the face of a card in a pose, in world space.
     *
     * @param pose the pose
     * @param normal receives x, y, z
     */
    void faceNormal(double[] pose, double[] normal) {
        double sinRoll = Math.sin(pose[ROLL]);
        normal[0] = -sinRoll * Math.cos(pose[YAW]);
        normal[1] = Math.cos(pose[ROLL]);
        normal[2] = sinRoll * Math.sin(pose[YAW]);
    }

    /**
     * Whether the camera sees the face of a card in a pose (rather than its back).
     *
     * @param pose the pose
     * @param normal the face normal of the pose
     * @return a positive value if the face is seen, a negative one if the
     *         back is seen; near zero the card is edge-on
     */
    double facing(double[] pose, double[] normal) {
        double vx = this.camera.position(0) - pose[X];
        double vy = this.camera.position(1) - pose[Y];
        double vz = this.camera.position(2) - pose[Z];
        double length = Math.sqrt(vx * vx + vy * vy + vz * vz);
        return (normal[0] * vx + normal[1] * vy + normal[2] * vz) / length;
    }

    /**
     * Projects the four corners of one printed side of a card to the frame,
     * in the order of that side's texture: uv (0,0), (1,0), (1,1), (0,1).
     *
     * @param pose the pose
     * @param face true for the face, false for the back
     * @param quad receives x0,y0,...,x3,y3 in frame pixels
     */
    void corners(double[] pose, boolean face, double[] quad) {
        double cosYaw = Math.cos(pose[YAW]);
        double sinYaw = Math.sin(pose[YAW]);
        double cosRoll = Math.cos(pose[ROLL]);
        double sinRoll = Math.sin(pose[ROLL]);
        double localY = face ? this.cardThickness / 2 : -this.cardThickness / 2;
        for (int corner = 0; corner < 4; corner++) {
            double u = corner == 1 || corner == 2 ? 1 : 0;
            double v = corner >= 2 ? 1 : 0;
            double localX = (u - HALF) * this.cardWidth;
            // The face's v runs toward -z of the card, the back's toward +z.
            double localZ = (face ? -(v - HALF) : v - HALF) * this.cardHeight;
            double rolledX = localX * cosRoll - localY * sinRoll;
            double rolledY = localX * sinRoll + localY * cosRoll;
            double worldX = pose[X] + rolledX * cosYaw + localZ * sinYaw;
            double worldY = pose[Y] + rolledY;
            double worldZ = pose[Z] - rolledX * sinYaw + localZ * cosYaw;
            this.camera.project(worldX, worldY, worldZ, this.scratch);
            quad[2 * corner] = this.scratch[0];
            quad[2 * corner + 1] = this.scratch[1];
        }
    }

    /**
     * Card width.
     *
     * @return the width in metres
     */
    double cardWidth() {
        return this.cardWidth;
    }

    /**
     * Card height.
     *
     * @return the height in metres
     */
    double cardHeight() {
        return this.cardHeight;
    }

    /**
     * World x of the deck.
     *
     * @return x in metres
     */
    double deckX() {
        return this.deckX;
    }

    /**
     * World z of the deck.
     *
     * @return z in metres
     */
    double deckZ() {
        return this.deckZ;
    }
}
