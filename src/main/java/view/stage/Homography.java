package view.stage;

import java.util.Arrays;

/**
 * A projective map of the plane: {@code (x, y) -> (u, v)} through a 3 x 3
 * matrix, as a flat card seen in perspective requires. Instances are mutable
 * so that the renderer can refill them every frame without allocating.
 */
public final class Homography {
    private static final int SIZE = 9;
    private static final int DIAGONAL_STEP = 4;
    private static final double SINGULAR = 1e-18;

    // Row-major: [m0 m1 m2; m3 m4 m5; m6 m7 m8].
    private final double[] m = new double[SIZE];

    /** Creates the identity map. */
    public Homography() {
        setIdentity();
    }

    /**
     * Creates the map that sends four points to four points.
     *
     * @param from four source points as x0,y0,...,x3,y3
     * @param to four target points in the same layout
     * @return the map with {@code map(from[k]) == to[k]}
     */
    public static Homography between(double[] from, double[] to) {
        Homography fromSquare = new Homography();
        fromSquare.setSquareToQuad(from);
        Homography toSquare = new Homography();
        toSquare.setInverseOf(fromSquare);
        Homography toQuad = new Homography();
        toQuad.setSquareToQuad(to);
        Homography result = new Homography();
        result.setProduct(toQuad, toSquare);
        return result;
    }

    /** Resets this map to the identity. */
    public void setIdentity() {
        Arrays.fill(this.m, 0);
        this.m[0] = 1;
        this.m[DIAGONAL_STEP] = 1;
        this.m[2 * DIAGONAL_STEP] = 1;
    }

    /**
     * Sets this map to the one that sends the unit square to a quadrilateral:
     * (0,0), (1,0), (1,1), (0,1) go to the four given points in that order
     * (Heckbert's closed form).
     *
     * @param quad the four points as x0,y0,...,x3,y3
     */
    public void setSquareToQuad(double[] quad) {
        double x0 = quad[0];
        double y0 = quad[1];
        double x1 = quad[2];
        double y1 = quad[3];
        double x2 = quad[4];
        double y2 = quad[5];
        double x3 = quad[6];
        double y3 = quad[7];
        double sumX = x0 - x1 + x2 - x3;
        double sumY = y0 - y1 + y2 - y3;
        double g = 0;
        double h = 0;
        if (sumX != 0 || sumY != 0) {
            double dx1 = x1 - x2;
            double dx2 = x3 - x2;
            double dy1 = y1 - y2;
            double dy2 = y3 - y2;
            double determinant = dx1 * dy2 - dy1 * dx2;
            if (Math.abs(determinant) < SINGULAR) {
                determinant = determinant < 0 ? -SINGULAR : SINGULAR;
            }
            g = (sumX * dy2 - sumY * dx2) / determinant;
            h = (dx1 * sumY - dy1 * sumX) / determinant;
        }
        this.m[0] = x1 - x0 + g * x1;
        this.m[1] = x3 - x0 + h * x3;
        this.m[2] = x0;
        this.m[3] = y1 - y0 + g * y1;
        this.m[4] = y3 - y0 + h * y3;
        this.m[5] = y0;
        this.m[6] = g;
        this.m[7] = h;
        this.m[8] = 1;
    }

    /**
     * Sets this map to the inverse of another one (up to scale, which a
     * projective map does not care about).
     *
     * @param other the map to invert; may be this map
     */
    public void setInverseOf(Homography other) {
        double[] a = other.m;
        double a0 = a[0];
        double a1 = a[1];
        double a2 = a[2];
        double a3 = a[3];
        double a4 = a[4];
        double a5 = a[5];
        double a6 = a[6];
        double a7 = a[7];
        double a8 = a[8];
        this.m[0] = a4 * a8 - a5 * a7;
        this.m[1] = a2 * a7 - a1 * a8;
        this.m[2] = a1 * a5 - a2 * a4;
        this.m[3] = a5 * a6 - a3 * a8;
        this.m[4] = a0 * a8 - a2 * a6;
        this.m[5] = a2 * a3 - a0 * a5;
        this.m[6] = a3 * a7 - a4 * a6;
        this.m[7] = a1 * a6 - a0 * a7;
        this.m[8] = a0 * a4 - a1 * a3;
        normalise();
    }

    /**
     * Sets this map to {@code first after second}: a point goes through
     * {@code second} and then through {@code first}.
     *
     * @param first the map applied last
     * @param second the map applied first
     */
    public void setProduct(Homography first, Homography second) {
        double[] a = first.m;
        double[] b = second.m;
        double c0 = a[0] * b[0] + a[1] * b[3] + a[2] * b[6];
        double c1 = a[0] * b[1] + a[1] * b[4] + a[2] * b[7];
        double c2 = a[0] * b[2] + a[1] * b[5] + a[2] * b[8];
        double c3 = a[3] * b[0] + a[4] * b[3] + a[5] * b[6];
        double c4 = a[3] * b[1] + a[4] * b[4] + a[5] * b[7];
        double c5 = a[3] * b[2] + a[4] * b[5] + a[5] * b[8];
        double c6 = a[6] * b[0] + a[7] * b[3] + a[8] * b[6];
        double c7 = a[6] * b[1] + a[7] * b[4] + a[8] * b[7];
        double c8 = a[6] * b[2] + a[7] * b[5] + a[8] * b[8];
        this.m[0] = c0;
        this.m[1] = c1;
        this.m[2] = c2;
        this.m[3] = c3;
        this.m[4] = c4;
        this.m[5] = c5;
        this.m[6] = c6;
        this.m[7] = c7;
        this.m[8] = c8;
        normalise();
    }

    /**
     * Copies another map into this one.
     *
     * @param other the map to copy
     */
    public void set(Homography other) {
        System.arraycopy(other.m, 0, this.m, 0, SIZE);
    }

    /**
     * Maps a point.
     *
     * @param x the source x
     * @param y the source y
     * @param out receives the mapped point in {@code out[0], out[1]}
     */
    public void map(double x, double y, double[] out) {
        double w = this.m[6] * x + this.m[7] * y + this.m[8];
        out[0] = (this.m[0] * x + this.m[1] * y + this.m[2]) / w;
        out[1] = (this.m[3] * x + this.m[4] * y + this.m[5]) / w;
    }

    /**
     * Copies the nine coefficients, row-major, into an array, for inner loops
     * that inline the map.
     *
     * @param out receives nine values starting at {@code offset}
     * @param offset the index of the first value
     */
    public void copyTo(double[] out, int offset) {
        System.arraycopy(this.m, 0, out, offset, SIZE);
    }

    private void normalise() {
        double scale = this.m[8];
        if (Math.abs(scale) > SINGULAR) {
            for (int i = 0; i < SIZE; i++) {
                this.m[i] /= scale;
            }
        }
    }
}
