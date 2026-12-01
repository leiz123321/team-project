package view.stage;

/**
 * The fixed game camera of the asset pack: projects world points (metres, y
 * up, the felt at y = 0) to frame pixels (x right, y down) with the
 * view-projection matrix recorded in the manifest, and maps frame pixels back
 * to the felt.
 */
public final class Camera {
    private static final int MATRIX_VALUES = 16;
    private static final int VECTOR_VALUES = 3;
    private static final double HALF = 0.5;
    /** Half the side of the square of felt used to derive the pixel-to-felt map, metres. */
    private static final double GROUND_PROBE = 0.5;

    /** Number of values of {@link #rayBasis()}: three world vectors. */
    public static final int RAY_BASIS_VALUES = 9;
    private static final int ROW = 4;

    private final double[] viewProjection;
    private final double[] rayBasis = new double[RAY_BASIS_VALUES];
    private final double[] position;
    private final int width;
    private final int height;
    private final Homography pixelToGround = new Homography();

    /**
     * Reads the camera from the manifest.
     *
     * @param manifest the pack manifest
     */
    public Camera(Manifest manifest) {
        this.viewProjection = manifest.numbers("camera.viewProjection", MATRIX_VALUES);
        this.position = manifest.numbers("camera.position", VECTOR_VALUES);
        this.width = manifest.integer("frame.width");
        this.height = manifest.integer("frame.height");
        buildRayBasis(manifest.numbers("camera.view", MATRIX_VALUES),
                manifest.numbers("camera.projection", MATRIX_VALUES));
        double[] ground = {-GROUND_PROBE, -GROUND_PROBE, GROUND_PROBE, -GROUND_PROBE,
            GROUND_PROBE, GROUND_PROBE, -GROUND_PROBE, GROUND_PROBE};
        double[] pixels = new double[ground.length];
        double[] point = new double[2];
        for (int i = 0; i < ground.length; i += 2) {
            project(ground[i], 0, ground[i + 1], point);
            pixels[i] = point[0];
            pixels[i + 1] = point[1];
        }
        this.pixelToGround.set(Homography.between(pixels, ground));
    }

    /**
     * A ray through frame position (px, py) has, in camera space, the
     * direction ((2 px / W - 1) / fx, (1 - 2 py / H) / fy, -1), with fx and
     * fy the diagonal of the projection matrix; the rows of the view matrix
     * turn it into the world. That is linear in the pixel position.
     */
    private void buildRayBasis(double[] view, double[] projection) {
        double fx = projection[0];
        double fy = projection[ROW + 1];
        for (int axis = 0; axis < VECTOR_VALUES; axis++) {
            double right = view[axis];
            double up = view[ROW + axis];
            double back = view[2 * ROW + axis];
            this.rayBasis[axis] = -right / fx + up / fy - back;
            this.rayBasis[VECTOR_VALUES + axis] = 2 * right / (this.width * fx);
            this.rayBasis[2 * VECTOR_VALUES + axis] = -2 * up / (this.height * fy);
        }
    }

    /**
     * The view rays of the camera. The ray through the frame position
     * (px, py) leaves the camera position in the world direction
     * {@code d0 + px * dx + py * dy}; that direction is scaled so that a
     * point {@code position + t * direction} lies at view depth {@code t}
     * (its distance along the view axis, the w of {@link #project}).
     *
     * @return d0, dx and dy, three values each; shared, do not modify
     */
    public double[] rayBasis() {
        return this.rayBasis;
    }

    /**
     * Projects a world point to the frame.
     *
     * @param x world x in metres
     * @param y world y (height above the felt) in metres
     * @param z world z in metres
     * @param out receives pixel x in {@code out[0]} and pixel y in {@code out[1]}
     * @return the clip-space w of the point: its distance along the view axis,
     *         by which the size of things on screen falls off
     */
    public double project(double x, double y, double z, double[] out) {
        double[] m = this.viewProjection;
        double clipX = m[0] * x + m[1] * y + m[2] * z + m[3];
        double clipY = m[4] * x + m[5] * y + m[6] * z + m[7];
        double clipW = m[12] * x + m[13] * y + m[14] * z + m[15];
        out[0] = (clipX / clipW + 1) * HALF * this.width;
        out[1] = (1 - clipY / clipW) * HALF * this.height;
        return clipW;
    }

    /**
     * Finds the point of the felt (y = 0) seen at a frame pixel.
     *
     * @param pixelX frame x
     * @param pixelY frame y
     * @param out receives world x in {@code out[0]} and world z in {@code out[1]}
     */
    public void toGround(double pixelX, double pixelY, double[] out) {
        this.pixelToGround.map(pixelX, pixelY, out);
    }

    /**
     * The map from frame pixels to the felt plane, as a projective map
     * {@code (pixel x, pixel y) -> (world x, world z)}.
     *
     * @return the shared instance; do not modify
     */
    public Homography pixelToGround() {
        return this.pixelToGround;
    }

    /**
     * Camera position.
     *
     * @param axis 0, 1 or 2 for x, y, z
     * @return the coordinate in metres
     */
    public double position(int axis) {
        return this.position[axis];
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
}
