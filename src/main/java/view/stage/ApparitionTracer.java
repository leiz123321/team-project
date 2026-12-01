package view.stage;

/**
 * Finds where a view ray meets the body of an apparition.
 *
 * <p>The body is what the 3D runtime draws: a front shell whose surface
 * stands {@code height * thickness} in front of the image plane and a
 * shallower back shell behind it, both over the same grid of triangles, both
 * pushed sideways by a ripple. The runtime first lays the nearest surface
 * of the figure into its depth buffer (the "skin": where the figure mask is
 * at least half and the figure is present), then draws both shells against
 * it. So of all the places where a ray crosses a shell, those up to the
 * nearest skin are seen, and none behind it; where the shells have no height
 * (the aura, the lettering, an open-air pane) front and back coincide and
 * both are seen. The runtime pushes the skin back by the depth its triangle
 * crosses within one render pixel (a polygon offset), so where the surface
 * turns away from the lens, along the limb of a rounded form, the skin lies
 * far behind it and the surfaces behind show through.
 *
 * <p>The ray is cast in the frame of the image. Where the shell is flat all
 * around, the ray meets it on the image plane and nothing else is done.
 * Otherwise a bound of the shell heights the ray can come across limits the
 * march to the slab the body can occupy; inside it the ray is followed from
 * cell to cell of the shell's grid (a linear search that cannot step over
 * anything), and on each triangle it passes over, where ray and shell are
 * both straight, the crossing is found exactly (one step of false position).
 *
 * <p>One tracer serves one thread. Rays are cast in groups that lie close
 * together on screen (the samples of one frame pixel): {@link #prime} sets
 * the group up, {@link #trace} casts one ray of it.
 */
final class ApparitionTracer {
    /** The fragment lies on the front shell. */
    static final int FRONT = 1;
    /** The fragment lies on the back shell. */
    static final int BACK = 2;
    /** Front and back shell coincide at the fragment. */
    static final int BOTH = FRONT | BACK;
    /** Most fragments kept along one ray. */
    static final int MAX_FRAGMENTS = 4;

    /** A crossing is closed in on until the ray is this close to the surface, metres. */
    private static final double TOLERANCE = 2e-8;
    /** The march starts this far outside the slab of the body, as a fraction of the slab. */
    private static final double SLAB_MARGIN = 1e-3;
    /** Crossings of the two shells closer than this in view depth are one place, metres. */
    private static final double COINCIDENT = 1e-7;
    private static final double HALF = 0.5;
    private static final int COLUMNS = ApparitionMaps.SHELL_COLUMNS;
    private static final int ROWS = ApparitionMaps.SHELL_ROWS;
    private static final int STRIDE = COLUMNS + 1;
    private static final int MASK = ApparitionMaps.MASK_CHANNELS;
    /** The runtime's polygon offset of the skin: this many times the depth slope of its triangle ... */
    private static final double SKIN_SLOPE_FACTOR = 1;
    /** ... plus this many of the smallest steps its depth buffer resolves. */
    private static final double SKIN_UNITS = 2;
    /** The smallest step of a depth buffer with a 24-bit mantissa, in window depth. */
    private static final double DEPTH_STEP = 1.0 / (1 << 24);
    /** One render pixel of the runtime is half a frame pixel. */
    private static final double RENDER_PIXEL = 0.5;
    /** A surface seen edge-on crosses no more depth than this within a render pixel, metres. */
    private static final double SLOPE_CAP = 1;
    /**
     * On a triangle that crosses more than this many times the depth the
     * flat image crosses within a render pixel, the mask of the skin is read
     * at the mip level of the triangle itself rather than that of the plane.
     */
    private static final double SKIN_LEVEL_STEEP = 1.5;
    private static final double TINY = 1e-30;

    /** Number of fragments of the last ray. */
    int count;
    /** Across the image, per fragment. */
    final double[] u = new double[MAX_FRAGMENTS];
    /** Up the image, per fragment. */
    final double[] v = new double[MAX_FRAGMENTS];
    /** View depth, per fragment. */
    final double[] depth = new double[MAX_FRAGMENTS];
    /** {@link #FRONT}, {@link #BACK} or {@link #BOTH}, per fragment. */
    final int[] shell = new int[MAX_FRAGMENTS];
    /** Slope of the fragment's triangle in the frame of the image: change of z per metre across. */
    final double[] slopeX = new double[MAX_FRAGMENTS];
    /** Change of z per metre up the image on the fragment's triangle. */
    final double[] slopeY = new double[MAX_FRAGMENTS];
    /** The triangle of the shell a fragment lies on: twice its cell's vertex index, plus one for the lower right. */
    final int[] triangle = new int[MAX_FRAGMENTS];
    /** Where the last ray met the image plane itself. */
    double planeU;
    double planeV;
    /** View depth at which the last ray met the image plane. */
    double planeDepth;
    /** Direction of the last ray in the frame of the image. */
    double dirX;
    double dirY;
    double dirZ;
    /** The depth the triangle of the first fragment of the last ray crosses within one render pixel. */
    double firstSlope;

    private final float[] across;
    private final double back;
    private final double skinBody;
    private final double skinPresence;
    private final double depthUnit;

    private ApparitionPose pose;
    private ApparitionMaps maps;
    private float[] rows;
    private float[] heights;
    private float[] peaks;
    private double invWidth;
    private double invHeight;
    private double thickness;
    private double limit;
    private double skinDepth;
    private boolean flat;

    // The ripple of the shell around the rays of the group in hand, as a function of where a ray is over the
    // image: its value at the anchor, and how it changes up and across the image.
    private double anchorU;
    private double anchorV;
    private double ripple;
    private double rippleUp;
    private double rippleUpUp;
    private double rippleAcross;
    private double unlean;

    // Where the ray is at the parameter last located, and how fast the ripple changes with the height there.
    private double atU;
    private double atV;
    private double atRippleUp;

    // The ray over the image, by depth past the plane.
    private double perDepthU;
    private double perDepthV;
    private double marchSlopeX;
    private double marchSlopeY;
    private int marchTriangle;

    ApparitionTracer(ApparitionLook look, float[] across, Manifest manifest) {
        this.across = across;
        this.back = look.reliefBack;
        this.skinBody = look.skinBody;
        this.skinPresence = look.skinPresence;
        // A step of window depth is worth depth^2 * (far - near) / (far * near) of view depth.
        double near = manifest.number("camera.near");
        double far = manifest.number("camera.far");
        this.depthUnit = SKIN_UNITS * DEPTH_STEP * (far - near) / (far * near);
    }

    /**
     * Sets the apparition the following rays are cast at.
     *
     * @param newPose its pose in this frame
     */
    void bind(ApparitionPose newPose) {
        this.pose = newPose;
        this.maps = newPose.maps;
        this.rows = newPose.rows;
        this.heights = newPose.maps.shell();
        this.peaks = newPose.maps.shellCells();
        this.invWidth = 1 / newPose.width;
        this.invHeight = 1 / newPose.height;
        this.thickness = newPose.thickness;
    }

    /**
     * Sets up a group of rays around a frame position. The shell is pushed
     * sideways by a ripple that changes slowly over the image; around the
     * place where the ray through this position meets the image plane it is
     * taken as a function of second order up the image and of first order
     * across it, which holds to a thousandth of a pixel over the stretch a
     * ray passes through the body.
     *
     * @param px frame x
     * @param py frame y
     */
    void prime(double px, double py) {
        ApparitionPose p = this.pose;
        double dz = p.ray0[2] + px * p.rayX[2] + py * p.rayY[2];
        double t = -p.eyeZ / dz;
        double x = p.eyeX + t * (p.ray0[0] + px * p.rayX[0] + py * p.rayY[0]);
        double y = p.eyeY + t * (p.ray0[1] + px * p.rayX[1] + py * p.rayY[1]);
        double up = y * this.invHeight;
        double flatU = x * this.invWidth + HALF;

        double row = up <= 0 ? 0 : up >= 1 ? ApparitionPose.ROWS : up * ApparitionPose.ROWS;
        int i = Math.min(ApparitionPose.ROWS - 1, (int) row);
        double f = row - i;
        int k = i * ApparitionPose.V_STRIDE;
        int next = k + ApparitionPose.V_STRIDE;
        int after = next + ApparitionPose.V_STRIDE;
        float[] r = this.rows;
        double plain = r[k + ApparitionPose.V_RIPPLE];
        double plainStep = r[next + ApparitionPose.V_RIPPLE] - plain;
        double plainBend = r[after + ApparitionPose.V_RIPPLE] - r[next + ApparitionPose.V_RIPPLE] - plainStep;
        double withCos = r[k + ApparitionPose.V_RIPPLE_COS];
        double cosStep = r[next + ApparitionPose.V_RIPPLE_COS] - withCos;
        double cosBend = r[after + ApparitionPose.V_RIPPLE_COS] - r[next + ApparitionPose.V_RIPPLE_COS] - cosStep;
        double withSin = r[k + ApparitionPose.V_RIPPLE_SIN];
        double sinStep = r[next + ApparitionPose.V_RIPPLE_SIN] - withSin;
        double sinBend = r[after + ApparitionPose.V_RIPPLE_SIN] - r[next + ApparitionPose.V_RIPPLE_SIN] - sinStep;

        double column = flatU <= 0 ? 0 : flatU >= 1 ? ApparitionPose.COLUMNS : flatU * ApparitionPose.COLUMNS;
        int j = Math.min(ApparitionPose.COLUMNS - 1, (int) column);
        double g = column - j;
        int m = j * ApparitionPose.U_STRIDE;
        float[] a = this.across;
        double cos = a[m + ApparitionPose.U_COS_RIPPLE] + (a[m + ApparitionPose.U_STRIDE
                + ApparitionPose.U_COS_RIPPLE] - a[m + ApparitionPose.U_COS_RIPPLE]) * g;
        double sin = a[m + ApparitionPose.U_SIN_RIPPLE] + (a[m + ApparitionPose.U_STRIDE
                + ApparitionPose.U_SIN_RIPPLE] - a[m + ApparitionPose.U_SIN_RIPPLE]) * g;

        double fineCos = withCos + cosStep * f;
        double fineSin = withSin + sinStep * f;
        this.ripple = plain + plainStep * f + fineCos * cos + fineSin * sin;
        this.rippleUp = (plainStep + cosStep * cos + sinStep * sin) * ApparitionPose.ROWS;
        this.rippleUpUp = (plainBend + cosBend * cos + sinBend * sin) * ApparitionPose.ROWS * ApparitionPose.ROWS;
        // The finer wave leans across the image: d/du of cos(5u) and sin(5u).
        this.rippleAcross = ApparitionLook.RIPPLE_FINE_ACROSS * (fineSin * cos - fineCos * sin);
        this.anchorV = up;
        this.anchorU = flatU - this.ripple * this.invWidth;
        this.unlean = 1 / (1 + this.rippleAcross * this.invWidth);
    }

    /**
     * Casts the view ray through a frame position and collects its fragments,
     * nearest first. The position must lie close to that of the last {@link #prime}.
     *
     * @param px frame x
     * @param py frame y
     */
    void trace(double px, double py) {
        ApparitionPose p = this.pose;
        this.dirX = p.ray0[0] + px * p.rayX[0] + py * p.rayY[0];
        this.dirY = p.ray0[1] + px * p.rayX[1] + py * p.rayY[1];
        this.dirZ = p.ray0[2] + px * p.rayX[2] + py * p.rayY[2];
        this.count = 0;
        this.firstSlope = 0;
        this.limit = Double.MAX_VALUE;
        this.skinDepth = Double.MAX_VALUE;
        this.flat = false;

        double plane = -p.eyeZ / this.dirZ;
        this.planeDepth = plane;
        locate(plane);
        this.planeU = this.atU;
        this.planeV = this.atV;

        // The largest height this ray can come across: 0 where the shell is flat all around.
        double bound = 0;
        if (this.thickness > 0) {
            bound = p.steep ? this.maps.shellPeak() : this.maps.shellReach(this.planeU, this.planeV);
        }
        if (bound <= 0) {
            // Flat here: the ray meets both shells on the image plane, and nothing lies behind.
            this.flat = true;
            if (this.planeU >= 0 && this.planeU <= 1 && this.planeV >= 0 && this.planeV <= 1) {
                this.u[0] = this.planeU;
                this.v[0] = this.planeV;
                this.depth[0] = plane;
                this.shell[0] = BOTH;
                this.slopeX[0] = 0;
                this.slopeY[0] = 0;
                this.triangle[0] = -1;
                this.count = 1;
                this.firstSlope = depthSlope(0, 0, plane);
            }
            return;
        }
        // Near the plane the ray runs straight over the image; the ripple of the shell shears it a little.
        this.perDepthV = this.dirY * this.invHeight;
        this.perDepthU = (this.dirX - this.atRippleUp * this.perDepthV) * this.invWidth * this.unlean;
        march(plane, bound);
    }

    /**
     * Whether the body hides a point on the last ray: whether the ray met
     * the skin of the figure in front of it.
     *
     * @param pointDepth view depth of the point
     * @return true if the skin lies nearer
     */
    boolean hides(double pointDepth) {
        if (this.flat) {
            return this.count > 0 && this.planeDepth < pointDepth
                    && isSkin(this.planeU, this.planeV, this.pose.skinMaskLevel);
        }
        return this.skinDepth < pointDepth;
    }

    /**
     * Follows the ray through the slab of the body, cell by cell of the
     * shell's grid, and collects the places where it crosses a shell. Over a
     * cell whose highest vertex lies under the ray (or, behind the plane,
     * whose back shell lies above it) nothing can be met; in the others the
     * ray is cut at the cell's diagonal into the stretches over its two
     * triangles, and on each stretch ray and shell are both straight, so a
     * crossing is found exactly.
     */
    private void march(double plane, double bound) {
        double reach = bound * this.thickness * (1 + SLAB_MARGIN) + TOLERANCE;
        double invZ = 1 / this.dirZ;
        double from = reach * invZ;
        double to = -this.back * reach * invZ;
        // The ray over the grid, by depth past the plane: columns to the right, rows down the image.
        double startX = this.planeU * COLUMNS;
        double startY = (1 - this.planeV) * ROWS;
        double perX = this.perDepthU * COLUMNS;
        double perY = -this.perDepthV * ROWS;
        double invX = perX != 0 ? 1 / perX : 0;
        double invY = perY != 0 ? 1 / perY : 0;
        if (perX != 0) {
            double a = -startX * invX;
            double b = (COLUMNS - startX) * invX;
            from = Math.max(from, Math.min(a, b));
            to = Math.min(to, Math.max(a, b));
        }
        else if (startX < 0 || startX > COLUMNS) {
            return;
        }
        if (perY != 0) {
            double a = -startY * invY;
            double b = (ROWS - startY) * invY;
            from = Math.max(from, Math.min(a, b));
            to = Math.min(to, Math.max(a, b));
        }
        else if (startY < 0 || startY > ROWS) {
            return;
        }
        if (!this.pose.steep && perY > 0) {
            // The ray comes down the image; further up than this it is still above everything it passes over.
            from = Math.max(from, -(this.maps.shellApproach(this.planeU, this.planeV) + 1) * invY);
        }
        if (from >= to) {
            return;
        }

        double x = startX + perX * from;
        double y = startY + perY * from;
        int column = (int) Math.floor(x);
        int row = (int) Math.floor(y);
        // A ray that starts on a grid line belongs to the cell it is heading into.
        if (perX < 0 && x == column) {
            column--;
        }
        if (perY < 0 && y == row) {
            row--;
        }
        column = column < 0 ? 0 : Math.min(column, COLUMNS - 1);
        row = row < 0 ? 0 : Math.min(row, ROWS - 1);
        int stepX = perX > 0 ? 1 : -1;
        int stepY = perY > 0 ? 1 : -1;
        double nextX = perX != 0 ? (column + (perX > 0 ? 1 : 0) - startX) * invX : Double.MAX_VALUE;
        double nextY = perY != 0 ? (row + (perY > 0 ? 1 : 0) - startY) * invY : Double.MAX_VALUE;
        double spanX = perX != 0 ? Math.abs(invX) : Double.MAX_VALUE;
        double spanY = perY != 0 ? Math.abs(invY) : Double.MAX_VALUE;
        float[] cellPeaks = this.peaks;
        float[] h = this.heights;
        double thick = this.thickness;
        double rear = this.back;
        double towardLens = this.dirZ;
        double s = from;
        // The height of the shell under the ray where it enters the cell in hand, if the cell before left it.
        boolean known = false;
        double enterHeight = 0;
        while (s < to && plane + s <= this.limit) {
            double leave = Math.min(Math.min(nextX, nextY), to);
            double peak = cellPeaks[row * COLUMNS + column] * thick;
            double enterZ = towardLens * s;
            double leaveZ = towardLens * leave;
            if (leaveZ <= peak && enterZ >= -rear * peak) {
                int vertex = row * STRIDE + column;
                double enterX = startX + perX * s - column;
                double enterY = startY + perY * s - row;
                double leaveX = startX + perX * leave - column;
                double leaveY = startY + perY * leave - row;
                double sideEnter = enterX + enterY - 1;
                double sideLeave = leaveX + leaveY - 1;
                if (!known) {
                    enterHeight = height(h, vertex, enterX, enterY, sideEnter) * thick;
                }
                double leaveHeight = height(h, vertex, leaveX, leaveY, sideLeave) * thick;
                if ((sideEnter > 0) != (sideLeave > 0) && sideEnter != sideLeave) {
                    // The ray crosses the diagonal the cell's two triangles share: two stretches.
                    double share = sideEnter / (sideEnter - sideLeave);
                    double midY = enterY + (leaveY - enterY) * share;
                    double mid = s + (leave - s) * share;
                    double midZ = towardLens * mid;
                    double midHeight = (h[vertex + 1] + (h[vertex + STRIDE] - h[vertex + 1]) * midY) * thick;
                    if (((enterZ - enterHeight > 0) != (midZ - midHeight > 0))
                            || ((enterZ + rear * enterHeight > 0) != (midZ + rear * midHeight > 0))) {
                        crossing(plane, vertex, sideEnter > 0, s, enterZ, enterHeight, mid, midZ, midHeight);
                    }
                    if (((midZ - midHeight > 0) != (leaveZ - leaveHeight > 0))
                            || ((midZ + rear * midHeight > 0) != (leaveZ + rear * leaveHeight > 0))) {
                        crossing(plane, vertex, sideLeave > 0, mid, midZ, midHeight, leave, leaveZ, leaveHeight);
                    }
                }
                else if (((enterZ - enterHeight > 0) != (leaveZ - leaveHeight > 0))
                        || ((enterZ + rear * enterHeight > 0) != (leaveZ + rear * leaveHeight > 0))) {
                    crossing(plane, vertex, sideEnter + sideLeave > 0, s, enterZ, enterHeight, leave, leaveZ,
                            leaveHeight);
                }
                enterHeight = leaveHeight;
                known = true;
            }
            else {
                known = false;
            }
            if (nextX <= nextY) {
                s = nextX;
                nextX += spanX;
                column += stepX;
                if (column < 0 || column >= COLUMNS) {
                    break;
                }
            }
            else {
                s = nextY;
                nextY += spanY;
                row += stepY;
                if (row < 0 || row >= ROWS) {
                    break;
                }
            }
        }
    }

    /**
     * Height of the shell at a point of a cell, in the cell's own
     * coordinates (x to the right, y down, 0..1). The cell's two triangles
     * share the diagonal x + y = 1; {@code side} is x + y - 1.
     */
    private static double height(float[] h, int vertex, double x, double y, double side) {
        if (side > 0) {
            double corner = h[vertex + STRIDE + 1];
            return corner + (h[vertex + STRIDE] - corner) * (1 - x) + (h[vertex + 1] - corner) * (1 - y);
        }
        double corner = h[vertex];
        return corner + (h[vertex + 1] - corner) * x + (h[vertex + STRIDE] - corner) * y;
    }

    /**
     * A stretch of the ray over one triangle of a cell on which it changes
     * sides of a shell: ray and shell are both straight there, so the
     * crossing follows from the two ends (z of the ray and height of the
     * shell at each, in metres).
     */
    private void crossing(double plane, int vertex, boolean lowerRight, double s1, double z1, double height1,
                          double s2, double z2, double height2) {
        float[] h = this.heights;
        // The triangle in the frame of the image: z = slopeX * x + slopeY * y + constant, in metres.
        if (lowerRight) {
            double corner = h[vertex + STRIDE + 1];
            this.marchSlopeX = (corner - h[vertex + STRIDE]) * COLUMNS * this.thickness * this.invWidth;
            this.marchSlopeY = (h[vertex + 1] - corner) * ROWS * this.thickness * this.invHeight;
        }
        else {
            double corner = h[vertex];
            this.marchSlopeX = (h[vertex + 1] - corner) * COLUMNS * this.thickness * this.invWidth;
            this.marchSlopeY = (corner - h[vertex + STRIDE]) * ROWS * this.thickness * this.invHeight;
        }
        this.marchTriangle = 2 * vertex + (lowerRight ? 1 : 0);
        double front1 = z1 - height1;
        double front2 = z2 - height2;
        double back1 = z1 + this.back * height1;
        double back2 = z2 + this.back * height2;
        boolean crossesFront = (front1 > 0) != (front2 > 0);
        boolean crossesBack = (back1 > 0) != (back2 > 0);
        if (crossesFront && crossesBack) {
            double atFront = s1 + (s2 - s1) * front1 / (front1 - front2);
            double atBack = s1 + (s2 - s1) * back1 / (back1 - back2);
            if (Math.abs(atFront - atBack) <= COINCIDENT) {
                add(BOTH, plane, atFront);
            }
            else if (atFront < atBack) {
                add(FRONT, plane, atFront);
                add(BACK, plane, atBack);
            }
            else {
                add(BACK, plane, atBack);
                add(FRONT, plane, atFront);
            }
        }
        else if (crossesFront) {
            add(FRONT, plane, s1 + (s2 - s1) * front1 / (front1 - front2));
        }
        else {
            add(BACK, plane, s1 + (s2 - s1) * back1 / (back1 - back2));
        }
    }

    /** Records a fragment if it lies on the image and in front of the skin; a fragment of the skin sets the limit. */
    private void add(int which, double plane, double s) {
        double t = plane + s;
        if (t > this.limit || this.count == MAX_FRAGMENTS) {
            return;
        }
        locate(t);
        if (this.atU < 0 || this.atU > 1 || this.atV < 0 || this.atV > 1) {
            return;
        }
        double side = which == BACK ? -this.back : 1;
        double slopeAcross = side * this.marchSlopeX;
        double slopeUp = side * this.marchSlopeY;
        int i = this.count++;
        this.u[i] = this.atU;
        this.v[i] = this.atV;
        this.depth[i] = t;
        this.shell[i] = which;
        this.slopeX[i] = slopeAcross;
        this.slopeY[i] = slopeUp;
        this.triangle[i] = this.marchTriangle;
        double slope = depthSlope(slopeAcross, slopeUp, t);
        if (i == 0) {
            this.firstSlope = slope;
        }
        // The skin shader reads the mask at the mip level of its own triangle: on one that is seen nearly
        // edge-on that level is high, and the figure blurs away there.
        double level = this.pose.skinMaskLevel;
        if (slope > SKIN_LEVEL_STEEP * this.pose.planeSlope) {
            level = maskLevel(slopeAcross, slopeUp, t);
        }
        if (isSkin(this.atU, this.atV, level)) {
            this.skinDepth = Math.min(this.skinDepth, t);
            this.limit = Math.min(this.limit, t + SKIN_SLOPE_FACTOR * slope + this.depthUnit * t * t);
        }
    }

    /**
     * The depth a triangle crosses within one render pixel where the last
     * ray meets it: the larger of the changes of view depth from one render
     * pixel to the next across and down the frame. It is what the runtime's
     * polygon offset pushes the skin back by.
     */
    private double depthSlope(double slopeAcross, double slopeUp, double t) {
        ApparitionPose p = this.pose;
        // The triangle is n . P = constant with n = (-slopeAcross, -slopeUp, 1); a ray meets it at t = c / (n . D).
        double along = this.dirZ - slopeAcross * this.dirX - slopeUp * this.dirY;
        double perColumn = p.rayX[2] - slopeAcross * p.rayX[0] - slopeUp * p.rayX[1];
        double perRow = p.rayY[2] - slopeAcross * p.rayY[0] - slopeUp * p.rayY[1];
        double steepest = Math.max(Math.abs(perColumn), Math.abs(perRow)) * RENDER_PIXEL * t;
        return Math.abs(along) * SLOPE_CAP <= steepest ? SLOPE_CAP : steepest / Math.abs(along);
    }

    /**
     * The mip level at which the runtime reads the mask on a triangle where
     * the last ray meets it: the base-2 logarithm of the longer of the two
     * steps the texture coordinate takes from one render pixel to the next.
     */
    private double maskLevel(double slopeAcross, double slopeUp, double t) {
        ApparitionPose p = this.pose;
        double along = this.dirZ - slopeAcross * this.dirX - slopeUp * this.dirY;
        if (Math.abs(along) < TINY) {
            return this.maps.maskLevelCount();
        }
        double shareColumn = (p.rayX[2] - slopeAcross * p.rayX[0] - slopeUp * p.rayX[1]) / along;
        double shareRow = (p.rayY[2] - slopeAcross * p.rayY[0] - slopeUp * p.rayY[1]) / along;
        double scaleU = t * RENDER_PIXEL * this.invWidth * this.maps.width();
        double scaleV = t * RENDER_PIXEL * this.invHeight * this.maps.height();
        double ux = (p.rayX[0] - this.dirX * shareColumn) * scaleU;
        double vx = (p.rayX[1] - this.dirY * shareColumn) * scaleV;
        double uy = (p.rayY[0] - this.dirX * shareRow) * scaleU;
        double vy = (p.rayY[1] - this.dirY * shareRow) * scaleV;
        return HALF * ApparitionMath.log2(Math.max(TINY, Math.max(ux * ux + vx * vx, uy * uy + vy * vy)));
    }

    /**
     * Whether the runtime's depth pre-pass keeps this place: the figure mask
     * is at least half there and the figure is present.
     */
    private boolean isSkin(double atU0, double atV0, double level) {
        double row = atV0 * ApparitionPose.ROWS;
        int i = Math.min(ApparitionPose.ROWS - 1, (int) row);
        int k = i * ApparitionPose.V_STRIDE + ApparitionPose.V_EXIST;
        double present = this.rows[k] + (this.rows[k + ApparitionPose.V_STRIDE] - this.rows[k]) * (row - i);
        if (present < this.skinPresence) {
            return false;
        }
        double clamped = Math.max(0, Math.min(this.maps.maskLevelCount() - 1, level));
        int lower = (int) clamped;
        double fraction = clamped - lower;
        double value = figureAt(lower, atU0, atV0);
        if (fraction > 0) {
            value += (figureAt(lower + 1, atU0, atV0) - value) * fraction;
        }
        return value >= this.skinBody;
    }

    private double figureAt(int level, double atU0, double atV0) {
        float[] data = this.maps.maskLevel(level);
        int w = this.maps.maskWidth(level);
        int h = this.maps.maskHeight(level);
        double x = atU0 * w - HALF;
        double y = (1 - atV0) * h - HALF;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        int xa = Math.max(0, x0);
        int xb = Math.min(w - 1, x0 + 1);
        int ya = Math.max(0, y0);
        int yb = Math.min(h - 1, y0 + 1);
        double top = data[MASK * (ya * w + xa)] * (1 - fx) + data[MASK * (ya * w + xb)] * fx;
        double bottom = data[MASK * (yb * w + xa)] * (1 - fx) + data[MASK * (yb * w + xb)] * fx;
        return top + (bottom - top) * fy;
    }

    /**
     * Finds the point of the image under the ray at a parameter: the texture
     * coordinate of the shell there. The shell is pushed sideways by the
     * ripple, so the coordinate across the image is taken back by it.
     */
    private void locate(double t) {
        double up = (this.pose.eyeY + t * this.dirY) * this.invHeight;
        double flatU = (this.pose.eyeX + t * this.dirX) * this.invWidth + HALF;
        double rise = up - this.anchorV;
        double slopeHere = this.rippleUp + this.rippleUpUp * rise;
        double rippleHere = this.ripple + (this.rippleUp + HALF * this.rippleUpUp * rise) * rise;
        // u = flatU - (rippleHere + rippleAcross * (u - anchorU)) / width, solved for u.
        this.atU = (flatU + (this.rippleAcross * this.anchorU - rippleHere) * this.invWidth) * this.unlean;
        this.atV = up;
        this.atRippleUp = slopeHere;
    }
}
