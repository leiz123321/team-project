package view.stage;

import java.util.Arrays;

/**
 * The artwork of one card face as surface albedo in linear light, with a box
 * mip chain, and the minification filter the pack documents under
 * {@code faces.filter}: per frame pixel 2 x 2 samples; per sample up to eight
 * trilinear taps along the long axis of the footprint ellipse, the mip level
 * chosen from its short axis; each sample weighted by how much of its render
 * pixel the printed face covers. This reproduces the anisotropic filtering of
 * the 3D runtime closely enough for a card to be relit in its slot.
 */
public final class FaceTexture {
    private static final int CHANNELS = 3;
    private static final int SUBSAMPLES = 2;
    private static final double SUBSAMPLE_STEP = 0.5;
    private static final double SUBSAMPLE_OFFSET = 0.25;
    private static final double MAX_ANISOTROPY = 8;
    private static final double TINY = 1e-12;
    private static final double MIN_AXIS = 1e-6;
    private static final double HALF = 0.5;
    private static final double LOG_2 = Math.log(2);

    private final float[][] levels;
    private final int[] widths;
    private final int[] heights;

    /**
     * Builds the mip chain of a face.
     *
     * @param width width of the artwork in pixels
     * @param height height of the artwork in pixels
     * @param srgb {@code width * height * 3} sRGB samples, row 0 = top of the card
     */
    public FaceTexture(int width, int height, byte[] srgb) {
        float[] decode = ColorMath.albedoTable8();
        float[] base = new float[width * height * CHANNELS];
        for (int i = 0; i < base.length; i++) {
            base[i] = decode[srgb[i] & ColorMath.MAX_8];
        }
        int count = 1;
        for (int w = width, h = height; w > 1 && h > 1; w = Math.max(1, w >> 1), h = Math.max(1, h >> 1)) {
            count++;
        }
        this.levels = new float[count][];
        this.widths = new int[count];
        this.heights = new int[count];
        this.levels[0] = base;
        this.widths[0] = width;
        this.heights[0] = height;
        for (int level = 1; level < count; level++) {
            int w = this.widths[level - 1];
            int h = this.heights[level - 1];
            this.widths[level] = Math.max(1, w >> 1);
            this.heights[level] = Math.max(1, h >> 1);
            this.levels[level] = halve(this.levels[level - 1], w, h, this.widths[level], this.heights[level]);
        }
    }

    /**
     * Number of mip levels; level 0 is the artwork itself.
     *
     * @return the level count
     */
    public int levelCount() {
        return this.levels.length;
    }

    /**
     * Width of a mip level.
     *
     * @param level the level
     * @return the width in texels
     */
    public int width(int level) {
        return this.widths[level];
    }

    /**
     * Height of a mip level.
     *
     * @param level the level
     * @return the height in texels
     */
    public int height(int level) {
        return this.heights[level];
    }

    /**
     * The linear RGB texels of a mip level, row 0 = top of the card.
     *
     * @param level the level
     * @return the shared array; do not modify
     */
    public float[] level(int level) {
        return this.levels[level];
    }

    /**
     * Filters the face as seen through a homography, for every pixel of a
     * frame rectangle.
     *
     * @param pixelToUv the map from frame pixels to texture uv (v runs bottom to top)
     * @param rect the frame rectangle: x, y, width, height
     * @param filter the filter settings of the pack
     * @return the albedo, three linear values per pixel of the rectangle
     */
    public float[] albedoMap(Homography pixelToUv, int[] rect, FaceFilter filter) {
        if (filter.windowed()) {
            return windowMap(pixelToUv, rect, filter);
        }
        int width = rect[2];
        int height = rect[3];
        float[] out = new float[width * height * CHANNELS];
        double[] acc = new double[CHANNELS];
        double[] plain = new double[CHANNELS];
        double[] one = new double[CHANNELS];
        double[] uv = new double[2];
        double[] uvRight = new double[2];
        double[] uvBelow = new double[2];
        double[] scratch = new double[2];
        int texWidth = this.widths[0];
        int texHeight = this.heights[0];
        double plainWeight = 1.0 / (SUBSAMPLES * SUBSAMPLES);
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                Arrays.fill(acc, 0);
                Arrays.fill(plain, 0);
                double total = 0;
                for (int sy = 0; sy < SUBSAMPLES; sy++) {
                    for (int sx = 0; sx < SUBSAMPLES; sx++) {
                        double px = rect[0] + i + SUBSAMPLE_OFFSET + SUBSAMPLE_STEP * sx;
                        double py = rect[1] + j + SUBSAMPLE_OFFSET + SUBSAMPLE_STEP * sy;
                        // One render pixel of the 3D runtime is half a frame pixel.
                        pixelToUv.map(px, py, uv);
                        pixelToUv.map(px + SUBSAMPLE_STEP, py, uvRight);
                        pixelToUv.map(px, py + SUBSAMPLE_STEP, uvBelow);
                        double u = uv[0];
                        double v = uv[1];
                        double weight = filter.coverage(pixelToUv, px, py, u, v, scratch);
                        double dux = uvRight[0] - u;
                        double dvx = uvRight[1] - v;
                        double duy = uvBelow[0] - u;
                        double dvy = uvBelow[1] - v;
                        double ax = dux * texWidth;
                        double bx = dvx * texHeight;
                        double ay = duy * texWidth;
                        double by = dvy * texHeight;
                        // The footprint is an ellipse; its axes are the singular values of the Jacobian in texels.
                        double e = ax * ax + bx * bx;
                        double f = ax * ay + bx * by;
                        double g = ay * ay + by * by;
                        double root = Math.sqrt(Math.max(0, (e - g) * (e - g) + 4 * f * f));
                        double longAxis = Math.sqrt((e + g + root) / 2);
                        double shortAxis = Math.sqrt(Math.max(TINY, (e + g - root) / 2));
                        double turn = HALF * Math.atan2(2 * f, e - g);
                        double cos = Math.cos(turn);
                        double sin = Math.sin(turn);
                        double majorU = dux * cos + duy * sin;
                        double majorV = dvx * cos + dvy * sin;
                        double ratio = Math.min(MAX_ANISOTROPY, longAxis / shortAxis);
                        int taps = Math.max(1, (int) Math.ceil(ratio));
                        double lod = Math.log(Math.max(MIN_AXIS, longAxis / ratio)) / LOG_2 + filter.lodBias();
                        Arrays.fill(one, 0);
                        for (int t = 0; t < taps; t++) {
                            double along = (t + HALF) / taps - HALF;
                            trilinear(ColorMath.clamp01(u + majorU * along), ColorMath.clamp01(v + majorV * along),
                                    lod, one, 1.0 / taps);
                        }
                        for (int c = 0; c < CHANNELS; c++) {
                            acc[c] += weight * one[c];
                            plain[c] += plainWeight * one[c];
                        }
                        total += weight;
                    }
                }
                // Where no sample lies on the face the white and black sprites are equal and the albedo is not used.
                int k = CHANNELS * (j * width + i);
                for (int c = 0; c < CHANNELS; c++) {
                    out[k + c] = (float) (total > 0 ? acc[c] / total : plain[c]);
                }
            }
        }
        return out;
    }

    /**
     * The face averaged over the pixel filter of the renderer that made the
     * pack: for every pixel, a grid of taps across the window, each weighted
     * by the window and counted only where it lies on the printed face.
     */
    private float[] windowMap(Homography pixelToUv, int[] rect, FaceFilter filter) {
        int width = rect[2];
        int height = rect[3];
        float[] out = new float[width * height * CHANNELS];
        int taps = filter.windowTaps();
        double step = filter.windowWidth() / taps;
        double[] offsets = new double[taps];
        double[] weights = new double[taps];
        for (int tap = 0; tap < taps; tap++) {
            offsets[tap] = (tap + HALF) * step - filter.windowWidth() / 2;
            weights[tap] = filter.window(offsets[tap]);
        }
        double[] acc = new double[CHANNELS];
        double[] uv = new double[2];
        double[] uvRight = new double[2];
        double[] uvBelow = new double[2];
        int texWidth = this.widths[0];
        int texHeight = this.heights[0];
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                double centreX = rect[0] + i + HALF;
                double centreY = rect[1] + j + HALF;
                // The stretch of artwork one tap stands for, in texels, sets the level it is read from.
                pixelToUv.map(centreX, centreY, uv);
                pixelToUv.map(centreX + step, centreY, uvRight);
                pixelToUv.map(centreX, centreY + step, uvBelow);
                double across = Math.hypot((uvRight[0] - uv[0]) * texWidth, (uvRight[1] - uv[1]) * texHeight);
                double down = Math.hypot((uvBelow[0] - uv[0]) * texWidth, (uvBelow[1] - uv[1]) * texHeight);
                // Taps up to two texels apart read the artwork as it is; beyond that, a level that keeps them so.
                double lod = Math.log(Math.max(MIN_AXIS, Math.max(across, down))) / LOG_2 - 1 + filter.lodBias();
                Arrays.fill(acc, 0);
                double total = 0;
                for (int ty = 0; ty < taps; ty++) {
                    for (int tx = 0; tx < taps; tx++) {
                        pixelToUv.map(centreX + offsets[tx], centreY + offsets[ty], uv);
                        if (filter.onFace(uv[0], uv[1])) {
                            double weight = weights[tx] * weights[ty];
                            trilinear(uv[0], uv[1], lod, acc, weight);
                            total += weight;
                        }
                    }
                }
                // Where no tap lies on the face the white and black sprites are equal and the albedo is not used.
                if (total > 0) {
                    int k = CHANNELS * (j * width + i);
                    for (int c = 0; c < CHANNELS; c++) {
                        out[k + c] = (float) (acc[c] / total);
                    }
                }
            }
        }
        return out;
    }

    private void trilinear(double u, double v, double lod, double[] acc, double weight) {
        double clamped = Math.max(0, Math.min(this.levels.length - 1, lod));
        int lower = (int) Math.floor(clamped);
        double fraction = clamped - lower;
        bilinear(lower, u, v, acc, weight * (1 - fraction));
        if (fraction > 0) {
            bilinear(Math.min(this.levels.length - 1, lower + 1), u, v, acc, weight * fraction);
        }
    }

    private void bilinear(int level, double u, double v, double[] acc, double weight) {
        float[] data = this.levels[level];
        int w = this.widths[level];
        int h = this.heights[level];
        double x = u * w - HALF;
        double y = (1 - v) * h - HALF;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        int xa = Math.max(0, Math.min(w - 1, x0));
        int xb = Math.max(0, Math.min(w - 1, x0 + 1));
        int ya = Math.max(0, Math.min(h - 1, y0));
        int yb = Math.max(0, Math.min(h - 1, y0 + 1));
        int topLeft = CHANNELS * (ya * w + xa);
        int topRight = CHANNELS * (ya * w + xb);
        int bottomLeft = CHANNELS * (yb * w + xa);
        int bottomRight = CHANNELS * (yb * w + xb);
        for (int c = 0; c < CHANNELS; c++) {
            double top = data[topLeft + c] * (1 - fx) + data[topRight + c] * fx;
            double bottom = data[bottomLeft + c] * (1 - fx) + data[bottomRight + c] * fx;
            acc[c] += weight * (top * (1 - fy) + bottom * fy);
        }
    }

    /**
     * Halves a level with a box filter. Sizes that are not even are handled by
     * weighting each source texel with the share of it that falls into the
     * target texel.
     */
    static float[] halve(float[] source, int w, int h, int newWidth, int newHeight) {
        float[] horizontal = new float[newWidth * h * CHANNELS];
        float[] out = new float[newWidth * newHeight * CHANNELS];
        for (int x = 0; x < newWidth; x++) {
            double from = x * (double) w / newWidth;
            double to = (x + 1) * (double) w / newWidth;
            for (int s = (int) Math.floor(from); s < (int) Math.ceil(to); s++) {
                float share = (float) ((Math.min(to, s + 1) - Math.max(from, s)) / (to - from));
                for (int y = 0; y < h; y++) {
                    int target = CHANNELS * (y * newWidth + x);
                    int origin = CHANNELS * (y * w + s);
                    horizontal[target] += share * source[origin];
                    horizontal[target + 1] += share * source[origin + 1];
                    horizontal[target + 2] += share * source[origin + 2];
                }
            }
        }
        for (int y = 0; y < newHeight; y++) {
            double from = y * (double) h / newHeight;
            double to = (y + 1) * (double) h / newHeight;
            for (int s = (int) Math.floor(from); s < (int) Math.ceil(to); s++) {
                float share = (float) ((Math.min(to, s + 1) - Math.max(from, s)) / (to - from));
                for (int x = 0; x < newWidth; x++) {
                    int target = CHANNELS * (y * newWidth + x);
                    int origin = CHANNELS * (s * newWidth + x);
                    out[target] += share * horizontal[origin];
                    out[target + 1] += share * horizontal[origin + 1];
                    out[target + 2] += share * horizontal[origin + 2];
                }
            }
        }
        return out;
    }
}
