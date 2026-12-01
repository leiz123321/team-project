package view.stage;

/**
 * The fragment shader of the apparition ({@code src/mirage.js}) evaluated on
 * the CPU: given a place on the body it reads the same textures with the
 * same filtering and returns the same premultiplied light and veil, term for
 * term and in the order of the shader.
 *
 * <p>Textures are read as the GPU reads them: the artwork and the mask
 * trilinearly from their mip chains, at the level that follows from how fast
 * the texture coordinate changes from one render pixel to the next, the
 * relief bilinearly. The artwork is filtered anisotropically, as its texture
 * is in the runtime: the level follows the short axis of the footprint and
 * the long axis is covered by taps (the rule the pack documents for the
 * faces; the number of taps is the ratio of the axes rounded, which is what
 * measures closest to the runtime's picture).
 *
 * <p>One shader serves one thread. A pixel is shaded by {@link #begin}, its
 * texture footprint ({@link #footprint}), optionally {@link #share}, and
 * then {@link #shade} for every fragment of every sample of the pixel; the
 * light adds up in {@link #red}, {@link #green}, {@link #blue} and
 * {@link #veil}.
 */
final class ApparitionShader {
    private static final int RGB = 3;
    private static final int MASK = ApparitionMaps.MASK_CHANNELS;
    private static final int RELIEF = ApparitionMaps.RELIEF_CHANNELS;
    private static final int RELIEF_PANE = 3;
    private static final double HALF = 0.5;
    private static final double MAX_ANISOTROPY = 8;
    private static final double TINY = 1e-18;
    private static final int POWER_STEPS = 1024;
    private static final float[] FRESNEL_TABLE = buildPower(ApparitionLook.FRESNEL_POWER);

    /** Light of the pixel so far, premultiplied, linear. */
    double red;
    double green;
    double blue;
    /** Veil of the pixel so far. */
    double veil;

    private final ApparitionLook look;
    private final float[] across;
    private final double tintRed;
    private final double tintGreen;
    private final double tintBlue;
    private final double tintPeak;
    private final double glow;
    private final float[] printTable;
    private final float[] inkTable;
    private boolean anisotropic = true;

    // The apparition in hand.
    private ApparitionPose pose;
    private float[] rows;
    private float[][] artLevels;
    private float[][] lumaLevels;
    private int[] artWidths;
    private int[] artHeights;
    private int artTop;
    private float[][] maskLevels;
    private int[] maskWidths;
    private int[] maskHeights;
    private int maskTop;
    private float[] relief;
    private int mapWidth;
    private int mapHeight;
    private float[] paper;
    private double gain;
    private double veilScale;

    // Texture footprint of the pixel being shaded: mip levels as a lower level and the share of the next one.
    private int artLower;
    private double artShare;
    private int blurLower;
    private double blurShare;
    private int echoLower;
    private double echoShare;
    private int maskLower;
    private double maskShare;
    private int taps;
    private double majorU;
    private double majorV;
    private double lineVisible;

    // What the samples of a pixel may share: the wide blur of the unsharp mask and the artwork of the echo.
    private boolean sharing;
    private double sharedBlurRed;
    private double sharedBlurGreen;
    private double sharedBlurBlue;
    private double sharedEcho;

    // The fragment in hand, between the steps of shade().
    private double lookU;
    private double lookV;
    private double exist;
    private double edge;
    private double newbornGain;
    private double maskFigure;
    private double maskAura;
    private double maskZone;
    private double slopeX;
    private double slopeY;
    private double paneHere;
    private double crispRed;
    private double crispGreen;
    private double crispBlue;
    private double lumaAcross;
    private double lumaUp;
    private double blurRed;
    private double blurGreen;
    private double blurBlue;
    private double matterRed;
    private double matterGreen;
    private double matterBlue;
    private double letter;

    ApparitionShader(ApparitionLook look, float[] across) {
        this.look = look;
        this.across = across;
        this.tintRed = look.tint[0];
        this.tintGreen = look.tint[1];
        this.tintBlue = look.tint[2];
        this.tintPeak = Math.max(this.tintRed, Math.max(this.tintGreen, this.tintBlue));
        this.glow = look.glow;
        // printed = art ^ (1 / gamma), looked up by the square root of the art so that the table is smooth at 0.
        this.printTable = buildPower(2 / look.letteringGamma);
        this.inkTable = buildPower(look.letteringGamma);
    }

    private static float[] buildPower(double exponent) {
        float[] table = new float[POWER_STEPS + 2];
        for (int i = 0; i <= POWER_STEPS + 1; i++) {
            table[i] = (float) Math.pow(Math.min(1.0, i / (double) POWER_STEPS), exponent);
        }
        return table;
    }

    /** A power of a value in 0..1 from a table; values outside are clamped. */
    private static double power(float[] table, double x) {
        double position = x <= 0 ? 0 : x >= 1 ? POWER_STEPS : x * POWER_STEPS;
        int i = (int) position;
        return table[i] + (table[i + 1] - table[i]) * (position - i);
    }

    /**
     * Chooses how the artwork is filtered: anisotropically (the default: it
     * is what the 3D runtime's GPU does), or with one tap at the level of the
     * long axis of the footprint. For measurements only.
     *
     * @param on true for the anisotropic rule
     */
    void setAnisotropic(boolean on) {
        this.anisotropic = on;
    }

    /**
     * Sets the apparition the following fragments belong to.
     *
     * @param newPose its pose in this frame
     */
    void bind(ApparitionPose newPose) {
        this.pose = newPose;
        ApparitionMaps maps = newPose.maps;
        FaceTexture art = maps.art();
        this.rows = newPose.rows;
        int levels = art.levelCount();
        if (this.artLevels == null || this.artLevels.length != levels) {
            this.artLevels = new float[levels][];
            this.lumaLevels = new float[levels][];
            this.artWidths = new int[levels];
            this.artHeights = new int[levels];
        }
        for (int level = 0; level < levels; level++) {
            this.artLevels[level] = art.level(level);
            this.lumaLevels[level] = maps.luminance(level);
            this.artWidths[level] = art.width(level);
            this.artHeights[level] = art.height(level);
        }
        this.artTop = levels - 1;
        int maskCount = maps.maskLevelCount();
        if (this.maskLevels == null || this.maskLevels.length != maskCount) {
            this.maskLevels = new float[maskCount][];
            this.maskWidths = new int[maskCount];
            this.maskHeights = new int[maskCount];
        }
        for (int level = 0; level < maskCount; level++) {
            this.maskLevels[level] = maps.maskLevel(level);
            this.maskWidths[level] = maps.maskWidth(level);
            this.maskHeights[level] = maps.maskHeight(level);
        }
        this.maskTop = maskCount - 1;
        this.relief = maps.relief();
        this.mapWidth = maps.width();
        this.mapHeight = maps.height();
        this.paper = maps.paper();
        this.gain = newPose.opacity * ApparitionLook.GAIN;
        this.veilScale = ApparitionLook.VEIL * newPose.opacity / ApparitionLook.REFERENCE_OPACITY;
    }

    /** Starts a pixel: no light yet, nothing shared. */
    void begin() {
        this.red = 0;
        this.green = 0;
        this.blue = 0;
        this.veil = 0;
        this.sharing = false;
    }

    /**
     * Sets the texture footprint of the pixel: how far the texture
     * coordinate moves from one render pixel to the next across and down
     * the frame. From it follow the mip levels, as on the GPU, and whether
     * the scan lines can be told apart.
     *
     * @param dudx change of u across one render pixel
     * @param dvdx change of v across one render pixel
     * @param dudy change of u down one render pixel
     * @param dvdy change of v down one render pixel
     */
    void footprint(double dudx, double dvdx, double dudy, double dvdy) {
        // The artwork: the footprint is an ellipse whose axes are the singular values of the Jacobian in texels.
        double ax = dudx * this.artWidths[0];
        double bx = dvdx * this.artHeights[0];
        double ay = dudy * this.artWidths[0];
        double by = dvdy * this.artHeights[0];
        double e = ax * ax + bx * bx;
        double f = ax * ay + bx * by;
        double g = ay * ay + by * by;
        double root = Math.sqrt((e - g) * (e - g) + 4 * f * f);
        double longAxis = Math.sqrt(Math.max(TINY, (e + g + root) * HALF));
        double shortAxis = Math.sqrt(Math.max(TINY, (e + g - root) * HALF));
        double level;
        if (this.anisotropic) {
            double ratio = Math.min(MAX_ANISOTROPY, longAxis / shortAxis);
            this.taps = Math.max(1, (int) Math.round(ratio));
            level = ApparitionMath.log2(longAxis / ratio);
            if (this.taps > 1) {
                // Direction of the long axis: the eigenvector of the larger eigenvalue, turned back into (u, v).
                double cosTwice = root > 0 ? (e - g) / root : 1;
                double cos = Math.sqrt(Math.max(0, (1 + cosTwice) * HALF));
                double sin = Math.copySign(Math.sqrt(Math.max(0, (1 - cosTwice) * HALF)), f);
                this.majorU = dudx * cos + dudy * sin;
                this.majorV = dvdx * cos + dvdy * sin;
            }
        }
        else {
            this.taps = 1;
            level = ApparitionMath.log2(longAxis);
        }
        double clamped = Math.max(0, Math.min(this.artTop, level));
        this.artLower = (int) clamped;
        this.artShare = clamped - this.artLower;
        clamped = Math.max(0, Math.min(this.artTop, level + ApparitionLook.UNSHARP_BIAS));
        this.blurLower = (int) clamped;
        this.blurShare = clamped - this.blurLower;
        clamped = Math.max(0, Math.min(this.artTop, level + ApparitionLook.ECHO_BIAS));
        this.echoLower = (int) clamped;
        this.echoShare = clamped - this.echoLower;

        // The mask has no anisotropic filtering: its level follows the longer of the two steps.
        double mx = dudx * this.mapWidth;
        double nx = dvdx * this.mapHeight;
        double my = dudy * this.mapWidth;
        double ny = dvdy * this.mapHeight;
        clamped = Math.max(0, Math.min(this.maskTop,
                HALF * ApparitionMath.log2(Math.max(TINY, Math.max(mx * mx + nx * nx, my * my + ny * ny)))));
        this.maskLower = (int) clamped;
        this.maskShare = clamped - this.maskLower;

        double lineStep = ApparitionLook.LINES * (Math.abs(dvdx) + Math.abs(dvdy));
        this.lineVisible = 1 - ApparitionMath.smoothstep(ApparitionLook.LINE_VISIBLE_FROM,
                ApparitionLook.LINE_VISIBLE_TO, lineStep);
    }

    /**
     * Reads, once for the pixel, the two lookups of the artwork that are so
     * wide that the samples of one pixel see the same thing: the blur of the
     * unsharp mask (2.5 mip levels up) and the artwork of the echo (3.5
     * levels up). Their texels span several pixels, so the mean over the
     * samples equals the value in the middle to within a few thousandths.
     * Only for a pixel whose samples lie on one piece of the surface.
     *
     * @param u across the image in the middle of the pixel
     * @param v up the image in the middle of the pixel
     */
    void share(double u, double v) {
        displace(u, v);
        readArt(this.blurLower, this.blurShare, this.lookU, this.lookV);
        this.sharedBlurRed = this.blurRed;
        this.sharedBlurGreen = this.blurGreen;
        this.sharedBlurBlue = this.blurBlue;
        this.sharedEcho = echoArt(echoU(this.lookU), echoV(this.lookV));
        this.sharing = true;
    }

    /**
     * Shades one fragment and adds its light to the pixel.
     *
     * @param u across the image at the fragment (the shader's vUv.x)
     * @param v up the image at the fragment (vUv.y)
     * @param depth view depth of the fragment
     * @param shells which shell the fragment lies on: {@link ApparitionTracer#FRONT},
     *        {@link ApparitionTracer#BACK}, or both where they coincide
     * @param dirX direction of the view ray in the frame of the image
     * @param dirY its y
     * @param dirZ its z
     * @param ownership the ownership window at the sample, 0..1
     * @param weight how many samples the fragment stands for
     */
    void shade(double u, double v, double depth, int shells, double dirX, double dirY, double dirZ,
               double ownership, double weight) {
        if (ownership <= 0) {
            return;
        }
        displace(u, v);
        if (this.exist <= 0) {
            return;
        }
        // The figure, its wide aura, the lettering region; the sculpted normal and the open-air pane.
        readMask(this.lookU, this.lookV);
        readRelief(this.lookU, this.lookV);
        ApparitionLook l = this.look;
        ApparitionPose p = this.pose;
        double zone = ApparitionMath.smoothstep(l.zoneFrom, l.zoneTo, this.maskZone);
        double paneBody = this.paneHere * l.pane;
        if (this.maskFigure <= 0 && this.maskAura <= 0 && zone <= 0 && paneBody <= 0) {
            return;
        }
        // Figures that run off the card thin into air; lettering is exempt from that fade.
        double envelope = (this.edge + (1 - this.edge) * zone) * this.exist * ownership * this.newbornGain;
        if (envelope <= 0) {
            return;
        }
        double density = ApparitionPose.lattice(p.density, u, v);
        double lines = 1 - ApparitionLook.LINE_DEPTH * this.lineVisible * (HALF + HALF * ApparitionMath.sin(
                ApparitionMath.TAU * (ApparitionLook.LINES * v - p.time * ApparitionLook.LINE_SPEED)));
        double common = density * p.flicker * lines * envelope;
        boolean front = (shells & ApparitionTracer.FRONT) != 0;
        if (this.maskFigure <= 0 && zone <= 0 && paneBody <= 0) {
            // Outside the body only the aura glows, and only on the near shell.
            if (front) {
                aura(this.maskAura * ApparitionLook.AURA * this.glow * common, weight);
            }
            return;
        }

        artwork(u, v, front);
        lettering(zone);
        double body = Math.max(Math.max(this.maskFigure, this.letter), paneBody);
        double thin = (1 - ApparitionMath.smoothstep(ApparitionLook.THIN_FROM, ApparitionLook.THIN_TO, this.maskAura))
                * (1 - zone);
        if (body <= 0) {
            if (front) {
                aura(this.maskAura * ApparitionLook.AURA * this.glow * common, weight);
            }
            return;
        }

        // The colour of the light: the cloth lifted a little, desaturated toward the tint, with a soft shoulder.
        double matterLuma = luma(this.matterRed, this.matterGreen, this.matterBlue);
        double lift = 1 + ApparitionLook.LIFT * (1 - matterLuma) * (1 - matterLuma);
        double grey = matterLuma * lift;
        double spectralRed = (grey + (this.matterRed * lift - grey) * l.saturation) * this.tintRed;
        double spectralGreen = (grey + (this.matterGreen * lift - grey) * l.saturation) * this.tintGreen;
        double spectralBlue = (grey + (this.matterBlue * lift - grey) * l.saturation) * this.tintBlue;
        double shoulder = 1 / (1 + ApparitionLook.SHOULDER * luma(spectralRed, spectralGreen, spectralBlue));
        spectralRed *= shoulder;
        spectralGreen *= shoulder;
        spectralBlue *= shoulder;

        // The lens and the lamp over the table as seen from the fragment, in the frame of the image.
        double inverseLength = 1 / Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        double viewX = -dirX * inverseLength;
        double viewY = -dirY * inverseLength;
        double viewZ = -dirZ * inverseLength;
        double lampX = p.lampX - (p.eyeX + depth * dirX);
        double lampY = p.lampY - (p.eyeY + depth * dirY);
        double lampZ = p.lampZ - (p.eyeZ + depth * dirZ);
        inverseLength = 1 / Math.sqrt(lampX * lampX + lampY * lampY + lampZ * lampZ);
        lampX *= inverseLength;
        lampY *= inverseLength;
        lampZ *= inverseLength;
        double normalZ = Math.sqrt(Math.max(ApparitionLook.NORMAL_FLOOR,
                1 - this.slopeX * this.slopeX - this.slopeY * this.slopeY));
        double broadLength = 1 / Math.sqrt(this.slopeX * this.slopeX + this.slopeY * this.slopeY + normalZ * normalZ);
        double hollowBody = ApparitionLook.HOLLOW + (1 - ApparitionLook.HOLLOW) * thin;
        double rim = body * ApparitionLook.FRESNEL * this.glow * (1 - zone);

        if (front) {
            // The surface: the sculpted normal, plus the engraving as a fine tooled relief.
            double here = luma(this.crispRed, this.crispGreen, this.crispBlue);
            double nx = this.slopeX - (this.lumaAcross - here) * ApparitionLook.TOOLED;
            double ny = this.slopeY - (this.lumaUp - here) * ApparitionLook.TOOLED;
            inverseLength = 1 / Math.sqrt(nx * nx + ny * ny + normalZ * normalZ);
            nx *= inverseLength;
            ny *= inverseLength;
            double nz = normalZ * inverseLength;
            double facing = Math.abs(nx * viewX + ny * viewY + nz * viewZ);
            double lit = Math.max(0, nx * lampX + ny * lampY + nz * lampZ);
            // The glint follows the broad form only; on tooled detail it would glitter.
            double halfX = lampX + viewX;
            double halfY = lampY + viewY;
            double halfZ = lampZ + viewZ;
            double glintBase = Math.max(0, (this.slopeX * halfX + this.slopeY * halfY + normalZ * halfZ)
                    * broadLength / Math.sqrt(halfX * halfX + halfY * halfY + halfZ * halfZ));
            double glint = glintPower(glintBase) * (1 - zone);
            double hollow = hollowBody * (ApparitionLook.FACING_BASE + ApparitionLook.FACING_GAIN * facing);
            // A larger, later, colder echo of the same figure, kept inside the body.
            double atEchoU = echoU(this.lookU);
            double atEchoV = echoV(this.lookV);
            double echo = (this.sharing ? this.sharedEcho : echoArt(atEchoU, atEchoV))
                    * figure(atEchoU, atEchoV) * body * l.echo * this.gain;

            double lamp = body * hollow * this.gain * (ApparitionLook.LAMP_BASE + ApparitionLook.LAMP_GAIN * lit);
            double plain = rim * power(FRESNEL_TABLE, 1 - facing) + body * thin * ApparitionLook.THIN_GLOW * this.glow
                    + this.letter * l.letteringFloor
                    + this.maskAura * (1 - body) * ApparitionLook.AURA * this.glow;
            double glintLight = body * glint * ApparitionLook.GLINT;
            double lightRed = (spectralRed * lamp + this.tintRed * (plain
                    + ApparitionLook.GLINT_COLOUR[0] * glintLight + ApparitionLook.ECHO_COLOUR[0] * echo)) * common;
            double lightGreen = (spectralGreen * lamp + this.tintGreen * (plain
                    + ApparitionLook.GLINT_COLOUR[1] * glintLight + ApparitionLook.ECHO_COLOUR[1] * echo)) * common;
            double lightBlue = (spectralBlue * lamp + this.tintBlue * (plain
                    + ApparitionLook.GLINT_COLOUR[2] * glintLight + ApparitionLook.ECHO_COLOUR[2] * echo)) * common;
            // Fold the sum back so the body never whites out.
            double fold = 1 / (1 + ApparitionLook.FOLD * Math.max(0, luma(lightRed, lightGreen, lightBlue)
                    - ApparitionLook.FOLD_KNEE));
            double veilHere = body * this.veilScale * density * envelope;
            double veilLight = ApparitionLook.VEIL_LIGHT * veilHere;
            lightRed = lightRed * fold + this.tintRed * veilLight;
            lightGreen = lightGreen * fold + this.tintGreen * veilLight;
            lightBlue = lightBlue * fold + this.tintBlue * veilLight;
            if (Math.max(lightRed, Math.max(lightGreen, lightBlue)) >= ApparitionLook.DISCARD_LIGHT
                    || veilHere >= ApparitionLook.DISCARD_VEIL) {
                this.red += lightRed * weight;
                this.green += lightGreen * weight;
                this.blue += lightBlue * weight;
                this.veil += veilHere * weight;
            }
        }
        if ((shells & ApparitionTracer.BACK) != 0) {
            // The far shell is seen through the body: dimmer, colder, without detail.
            double nx = this.slopeX * broadLength;
            double ny = this.slopeY * broadLength;
            double nz = -normalZ * broadLength;
            double facing = Math.abs(nx * viewX + ny * viewY + nz * viewZ);
            double lit = Math.max(0, nx * lampX + ny * lampY + nz * lampZ);
            double hollow = hollowBody * (ApparitionLook.FACING_BASE + ApparitionLook.FACING_GAIN * facing);
            double lamp = body * hollow * this.gain * ApparitionLook.BACK_SHELL
                    * (ApparitionLook.LAMP_BASE + ApparitionLook.LAMP_GAIN * lit);
            double plain = rim * power(FRESNEL_TABLE, 1 - facing);
            double lightRed = (spectralRed * lamp + this.tintRed * plain) * common;
            double lightGreen = (spectralGreen * lamp + this.tintGreen * plain) * common;
            double lightBlue = (spectralBlue * lamp + this.tintBlue * plain) * common;
            double fold = 1 / (1 + ApparitionLook.FOLD * Math.max(0, luma(lightRed, lightGreen, lightBlue)
                    - ApparitionLook.FOLD_KNEE));
            if (Math.max(lightRed, Math.max(lightGreen, lightBlue)) * fold >= ApparitionLook.DISCARD_LIGHT) {
                this.red += lightRed * fold * weight;
                this.green += lightGreen * fold * weight;
                this.blue += lightBlue * fold * weight;
            }
        }
    }

    /**
     * Where the picture is read for a place on the body, and how much of the
     * figure exists there. The air is troubled, so the picture is read a
     * little to the side and a little up or down; the figure rises behind a
     * front and leaves behind an uneven seam; it fades toward the borders of
     * the image.
     */
    private void displace(double u, double v) {
        ApparitionPose p = this.pose;
        float[] r = this.rows;
        double row = v <= 0 ? 0 : v >= 1 ? ApparitionPose.ROWS : v * ApparitionPose.ROWS;
        int i = Math.min(ApparitionPose.ROWS - 1, (int) row);
        double f = row - i;
        int k = i * ApparitionPose.V_STRIDE;
        int next = k + ApparitionPose.V_STRIDE;

        if (p.dissolve > 0) {
            double seam = p.seam + ApparitionPose.lattice(p.wobble, u, v);
            this.exist = (r[k + ApparitionPose.V_RISEN] + (r[next + ApparitionPose.V_RISEN]
                    - r[k + ApparitionPose.V_RISEN]) * f)
                    * (1 - ApparitionMath.smoothstep(seam - this.look.seamWidth, seam, v));
        }
        else {
            this.exist = r[k + ApparitionPose.V_EXIST] + (r[next + ApparitionPose.V_EXIST]
                    - r[k + ApparitionPose.V_EXIST]) * f;
        }

        float[] a = this.across;
        double column = u <= 0 ? 0 : u >= 1 ? ApparitionPose.COLUMNS : u * ApparitionPose.COLUMNS;
        int j = Math.min(ApparitionPose.COLUMNS - 1, (int) column);
        double g = column - j;
        int m = j * ApparitionPose.U_STRIDE;
        int right = m + ApparitionPose.U_STRIDE;

        double waves = r[k + ApparitionPose.V_WAVE] + (r[next + ApparitionPose.V_WAVE]
                - r[k + ApparitionPose.V_WAVE]) * f
                + (r[k + ApparitionPose.V_WAVE_COS] + (r[next + ApparitionPose.V_WAVE_COS]
                - r[k + ApparitionPose.V_WAVE_COS]) * f)
                * (a[m + ApparitionPose.U_COS_WAVE] + (a[right + ApparitionPose.U_COS_WAVE]
                - a[m + ApparitionPose.U_COS_WAVE]) * g)
                + (r[k + ApparitionPose.V_WAVE_SIN] + (r[next + ApparitionPose.V_WAVE_SIN]
                - r[k + ApparitionPose.V_WAVE_SIN]) * f)
                * (a[m + ApparitionPose.U_SIN_WAVE] + (a[right + ApparitionPose.U_SIN_WAVE]
                - a[m + ApparitionPose.U_SIN_WAVE]) * g);
        double shift = (r[k + ApparitionPose.V_SHIFT] + (r[next + ApparitionPose.V_SHIFT]
                - r[k + ApparitionPose.V_SHIFT]) * f) * waves;
        double drop = (p.clockSin * (a[m + ApparitionPose.U_COS_DROP] + (a[right + ApparitionPose.U_COS_DROP]
                - a[m + ApparitionPose.U_COS_DROP]) * g)
                + p.clockCos * (a[m + ApparitionPose.U_SIN_DROP] + (a[right + ApparitionPose.U_SIN_DROP]
                - a[m + ApparitionPose.U_SIN_DROP]) * g))
                * (r[k + ApparitionPose.V_DROP] + (r[next + ApparitionPose.V_DROP]
                - r[k + ApparitionPose.V_DROP]) * f);
        this.lookU = u + shift;
        this.lookV = v + drop;
        this.edge = (a[m + ApparitionPose.U_EDGE] + (a[right + ApparitionPose.U_EDGE]
                - a[m + ApparitionPose.U_EDGE]) * g)
                * (r[k + ApparitionPose.V_EDGE] + (r[next + ApparitionPose.V_EDGE]
                - r[k + ApparitionPose.V_EDGE]) * f);
        this.newbornGain = r[k + ApparitionPose.V_GAIN] + (r[next + ApparitionPose.V_GAIN]
                - r[k + ApparitionPose.V_GAIN]) * f;
    }

    /**
     * The artwork at the fragment: a prismatic fringe (red and blue are read
     * a little further out and in), then an unsharp mask against a wide
     * blur; and, on the near shell, the brightness one step across and one
     * step up, from which the tooled relief takes its slope.
     */
    private void artwork(double u, double v, boolean front) {
        double fringeU = (u - HALF) * ApparitionLook.FRINGE;
        double fringeV = (v - HALF) * ApparitionLook.FRINGE;
        double r = 0;
        double g = 0;
        double b = 0;
        double stepAcross = 0;
        double stepUp = 0;
        double weight = 1.0 / this.taps;
        for (int tap = 0; tap < this.taps; tap++) {
            double tu = this.lookU;
            double tv = this.lookV;
            if (this.taps > 1) {
                double along = (tap + HALF) * weight - HALF;
                tu += this.majorU * along;
                tv += this.majorV * along;
            }
            float[] lower = this.artLevels[this.artLower];
            int w = this.artWidths[this.artLower];
            int h = this.artHeights[this.artLower];
            double tapRed = texel(lower, w, h, RGB, 0, tu + fringeU, tv + fringeV);
            double tapGreen = texel(lower, w, h, RGB, 1, tu, tv);
            double tapBlue = texel(lower, w, h, RGB, 2, tu - fringeU, tv - fringeV);
            double tapAcross = 0;
            double tapUp = 0;
            if (front) {
                float[] lumaLower = this.lumaLevels[this.artLower];
                tapAcross = texel(lumaLower, w, h, 1, 0, tu + ApparitionLook.TOOLED_STEP_U, tv);
                tapUp = texel(lumaLower, w, h, 1, 0, tu, tv + ApparitionLook.TOOLED_STEP_V);
            }
            if (this.artShare > 0) {
                int above = this.artLower + 1;
                float[] upper = this.artLevels[above];
                w = this.artWidths[above];
                h = this.artHeights[above];
                tapRed += (texel(upper, w, h, RGB, 0, tu + fringeU, tv + fringeV) - tapRed) * this.artShare;
                tapGreen += (texel(upper, w, h, RGB, 1, tu, tv) - tapGreen) * this.artShare;
                tapBlue += (texel(upper, w, h, RGB, 2, tu - fringeU, tv - fringeV) - tapBlue) * this.artShare;
                if (front) {
                    float[] lumaUpper = this.lumaLevels[above];
                    tapAcross += (texel(lumaUpper, w, h, 1, 0, tu + ApparitionLook.TOOLED_STEP_U, tv) - tapAcross)
                            * this.artShare;
                    tapUp += (texel(lumaUpper, w, h, 1, 0, tu, tv + ApparitionLook.TOOLED_STEP_V) - tapUp)
                            * this.artShare;
                }
            }
            r += weight * tapRed;
            g += weight * tapGreen;
            b += weight * tapBlue;
            stepAcross += weight * tapAcross;
            stepUp += weight * tapUp;
        }
        this.crispRed = r;
        this.crispGreen = g;
        this.crispBlue = b;
        this.lumaAcross = stepAcross;
        this.lumaUp = stepUp;
        if (this.sharing) {
            this.blurRed = this.sharedBlurRed;
            this.blurGreen = this.sharedBlurGreen;
            this.blurBlue = this.sharedBlurBlue;
        }
        else {
            readArt(this.blurLower, this.blurShare, this.lookU, this.lookV);
        }
        this.matterRed = Math.max(0, r + (r - this.blurRed) * ApparitionLook.UNSHARP);
        this.matterGreen = Math.max(0, g + (g - this.blurGreen) * ApparitionLook.UNSHARP);
        this.matterBlue = Math.max(0, b + (b - this.blurBlue) * ApparitionLook.UNSHARP);
    }

    /**
     * The corner index is lettering: its coverage is the ink itself, keyed
     * against this card's paper at the resolution of the artwork, so its
     * edge can never be a rim of paper. Inside the lettering zone the colour
     * that is shaded turns from the artwork to the ink.
     */
    private void lettering(double zone) {
        this.letter = 0;
        if (zone <= 0) {
            return;
        }
        ApparitionLook l = this.look;
        double printedRed = power(this.printTable, Math.sqrt(Math.max(0, this.crispRed)));
        double printedGreen = power(this.printTable, Math.sqrt(Math.max(0, this.crispGreen)));
        double printedBlue = power(this.printTable, Math.sqrt(Math.max(0, this.crispBlue)));
        double offPaper = Math.max(Math.abs(printedRed - this.paper[0]),
                Math.max(Math.abs(printedGreen - this.paper[1]), Math.abs(printedBlue - this.paper[2])));
        double cover = ApparitionMath.smoothstep(l.coverFrom, l.coverTo, offPaper);
        this.letter = zone * cover;
        // Along an anti-aliased edge the print is ink mixed with paper: take the paper back out.
        double unmix = 1 / Math.max(cover, l.unmix);
        double inkRed = power(this.inkTable, this.paper[0] + (printedRed - this.paper[0]) * unmix);
        double inkGreen = power(this.inkTable, this.paper[1] + (printedGreen - this.paper[1]) * unmix);
        double inkBlue = power(this.inkTable, this.paper[2] + (printedBlue - this.paper[2]) * unmix);
        this.matterRed += (inkRed - this.matterRed) * zone;
        this.matterGreen += (inkGreen - this.matterGreen) * zone;
        this.matterBlue += (inkBlue - this.matterBlue) * zone;
    }

    /** Adds the glow of the aura outside the body, unless the runtime would discard so faint a fragment. */
    private void aura(double amount, double weight) {
        if (amount * this.tintPeak >= ApparitionLook.DISCARD_LIGHT) {
            this.red += this.tintRed * amount * weight;
            this.green += this.tintGreen * amount * weight;
            this.blue += this.tintBlue * amount * weight;
        }
    }

    private static double luma(double r, double g, double b) {
        return ApparitionLook.LUMA_RED * r + ApparitionLook.LUMA_GREEN * g + ApparitionLook.LUMA_BLUE * b;
    }

    /** x to the power of the glint, a whole number, by squaring. */
    private static double glintPower(double x) {
        double power = 1;
        double square = x;
        for (int bits = ApparitionLook.GLINT_POWER; bits > 0; bits >>= 1) {
            if ((bits & 1) != 0) {
                power *= square;
            }
            square *= square;
        }
        return power;
    }

    /** Where the echo reads the picture, across the image: a little larger, and drifting with the clock. */
    private double echoU(double lookU0) {
        return (lookU0 - ApparitionLook.ECHO_CENTRE_U) * ApparitionLook.ECHO_SCALE + ApparitionLook.ECHO_CENTRE_U
                + this.pose.echoDrift;
    }

    /** Where the echo reads the picture, up the image. */
    private static double echoV(double lookV0) {
        return (lookV0 - ApparitionLook.ECHO_CENTRE_V) * ApparitionLook.ECHO_SCALE + ApparitionLook.ECHO_CENTRE_V
                + ApparitionLook.ECHO_DROP;
    }

    // -- Texture readers ---------------------------------------------------------

    /**
     * One channel of a texture at a texture coordinate, bilinear, clamped to
     * the edge. Row 0 of the data is the top; v runs from the bottom up.
     */
    private static double texel(float[] data, int w, int h, int stride, int channel, double u, double v) {
        double x = u * w - HALF;
        double y = (1 - v) * h - HALF;
        if (x >= 0 && y >= 0 && x < w - 1 && y < h - 1) {
            // Away from the border: no clamping, and the truncation is the floor.
            int x0 = (int) x;
            int y0 = (int) y;
            float fx = (float) (x - x0);
            int a = (y0 * w + x0) * stride + channel;
            int c = a + w * stride;
            float top = data[a] + (data[a + stride] - data[a]) * fx;
            float bottom = data[c] + (data[c + stride] - data[c]) * fx;
            return top + (bottom - top) * (float) (y - y0);
        }
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        int xa = Math.max(0, Math.min(w - 1, x0));
        int xb = Math.max(0, Math.min(w - 1, x0 + 1));
        int ya = Math.max(0, Math.min(h - 1, y0)) * w;
        int yb = Math.max(0, Math.min(h - 1, y0 + 1)) * w;
        int a = (ya + xa) * stride + channel;
        int b = (ya + xb) * stride + channel;
        int c = (yb + xa) * stride + channel;
        int d = (yb + xb) * stride + channel;
        double top = data[a] + (data[b] - data[a]) * fx;
        double bottom = data[c] + (data[d] - data[c]) * fx;
        return top + (bottom - top) * fy;
    }

    /** The luminance of the artwork the echo is made of, trilinear at the echo's level. */
    private double echoArt(double u, double v) {
        int level = this.echoLower;
        double value = texel(this.lumaLevels[level], this.artWidths[level], this.artHeights[level], 1, 0, u, v);
        if (this.echoShare > 0) {
            level++;
            value += (texel(this.lumaLevels[level], this.artWidths[level], this.artHeights[level], 1, 0, u, v)
                    - value) * this.echoShare;
        }
        return value;
    }

    /** The figure channel of the mask, trilinear at the pixel's mask level. */
    private double figure(double u, double v) {
        int level = this.maskLower;
        double value = texel(this.maskLevels[level], this.maskWidths[level], this.maskHeights[level], MASK, 0, u, v);
        if (this.maskShare > 0) {
            level++;
            value += (texel(this.maskLevels[level], this.maskWidths[level], this.maskHeights[level], MASK, 0, u, v)
                    - value) * this.maskShare;
        }
        return value;
    }

    /** Reads figure, aura and lettering region of the mask trilinearly. */
    private void readMask(double u, double v) {
        this.maskFigure = 0;
        this.maskAura = 0;
        this.maskZone = 0;
        addMask(this.maskLower, u, v, 1 - this.maskShare);
        if (this.maskShare > 0) {
            addMask(this.maskLower + 1, u, v, this.maskShare);
        }
    }

    private void addMask(int level, double u, double v, double weight) {
        float[] data = this.maskLevels[level];
        int w = this.maskWidths[level];
        int h = this.maskHeights[level];
        double x = u * w - HALF;
        double y = (1 - v) * h - HALF;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        int a;
        int b;
        int c;
        int d;
        if (x0 >= 0 && y0 >= 0 && x0 < w - 1 && y0 < h - 1) {
            a = MASK * (y0 * w + x0);
            b = a + MASK;
            c = a + MASK * w;
            d = c + MASK;
        }
        else {
            int xa = Math.max(0, Math.min(w - 1, x0));
            int xb = Math.max(0, Math.min(w - 1, x0 + 1));
            int ya = Math.max(0, Math.min(h - 1, y0)) * w;
            int yb = Math.max(0, Math.min(h - 1, y0 + 1)) * w;
            a = MASK * (ya + xa);
            b = MASK * (ya + xb);
            c = MASK * (yb + xa);
            d = MASK * (yb + xb);
        }
        double wa = (1 - fx) * (1 - fy) * weight;
        double wb = fx * (1 - fy) * weight;
        double wc = (1 - fx) * fy * weight;
        double wd = fx * fy * weight;
        this.maskFigure += data[a] * wa + data[b] * wb + data[c] * wc + data[d] * wd;
        this.maskAura += data[a + 1] * wa + data[b + 1] * wb + data[c + 1] * wc + data[d + 1] * wd;
        this.maskZone += data[a + 2] * wa + data[b + 2] * wb + data[c + 2] * wc + data[d + 2] * wd;
    }

    /** Reads the sculpted normal and the pane of the relief bilinearly (the runtime gives it no mip chain). */
    private void readRelief(double u, double v) {
        float[] data = this.relief;
        int w = this.mapWidth;
        int h = this.mapHeight;
        double x = u * w - HALF;
        double y = (1 - v) * h - HALF;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        int xa = Math.max(0, Math.min(w - 1, x0));
        int xb = Math.max(0, Math.min(w - 1, x0 + 1));
        int ya = Math.max(0, Math.min(h - 1, y0)) * w;
        int yb = Math.max(0, Math.min(h - 1, y0 + 1)) * w;
        int a = RELIEF * (ya + xa);
        int b = RELIEF * (ya + xb);
        int c = RELIEF * (yb + xa);
        int d = RELIEF * (yb + xb);
        double wa = (1 - fx) * (1 - fy);
        double wb = fx * (1 - fy);
        double wc = (1 - fx) * fy;
        double wd = fx * fy;
        this.slopeX = data[a] * wa + data[b] * wb + data[c] * wc + data[d] * wd;
        this.slopeY = data[a + 1] * wa + data[b + 1] * wb + data[c + 1] * wc + data[d + 1] * wd;
        this.paneHere = data[a + RELIEF_PANE] * wa + data[b + RELIEF_PANE] * wb + data[c + RELIEF_PANE] * wc
                + data[d + RELIEF_PANE] * wd;
    }

    /** The three channels of the artwork at one place, trilinear, into the blur fields. */
    private void readArt(int lower, double share, double u, double v) {
        this.blurRed = 0;
        this.blurGreen = 0;
        this.blurBlue = 0;
        addArt(lower, u, v, 1 - share);
        if (share > 0) {
            addArt(lower + 1, u, v, share);
        }
    }

    private void addArt(int level, double u, double v, double weight) {
        float[] data = this.artLevels[level];
        int w = this.artWidths[level];
        int h = this.artHeights[level];
        double x = u * w - HALF;
        double y = (1 - v) * h - HALF;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        int xa = Math.max(0, Math.min(w - 1, x0));
        int xb = Math.max(0, Math.min(w - 1, x0 + 1));
        int ya = Math.max(0, Math.min(h - 1, y0)) * w;
        int yb = Math.max(0, Math.min(h - 1, y0 + 1)) * w;
        int a = RGB * (ya + xa);
        int b = RGB * (ya + xb);
        int c = RGB * (yb + xa);
        int d = RGB * (yb + xb);
        double wa = (1 - fx) * (1 - fy) * weight;
        double wb = fx * (1 - fy) * weight;
        double wc = (1 - fx) * fy * weight;
        double wd = fx * fy * weight;
        this.blurRed += data[a] * wa + data[b] * wb + data[c] * wc + data[d] * wd;
        this.blurGreen += data[a + 1] * wa + data[b + 1] * wb + data[c + 1] * wc + data[d + 1] * wd;
        this.blurBlue += data[a + 2] * wa + data[b + 2] * wb + data[c + 2] * wc + data[d + 2] * wd;
    }
}
