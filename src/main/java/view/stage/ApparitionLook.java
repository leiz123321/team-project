package view.stage;

/**
 * The constants of the apparition. Those the manifest of the pack records
 * are read from it; the rest are the literals of the 3D runtime's shaders
 * ({@code src/mirage.js}), which the manifest does not carry: they are named
 * here once, in the order the shaders use them.
 */
final class ApparitionLook {
    // -- Geometry of the shell (vertex shader) --------------------------------
    /** Sideways ripple of the image at its top, metres. */
    static final double RIPPLE_BASE = 0.00012;
    /** Additional ripple toward the bottom of the image, metres. */
    static final double RIPPLE_BOTTOM = 0.0008;
    /** How quickly the ripple grows toward the bottom: (1 - v) to this power. */
    static final double RIPPLE_BOTTOM_POWER = 1.7;
    /** Waves of the ripple up the image, radians per image height. */
    static final double RIPPLE_WAVES = 14.0;
    /** Strength of the finer second wave of the ripple. */
    static final double RIPPLE_FINE = 0.34;
    /** Waves of the finer ripple up the image. */
    static final double RIPPLE_FINE_WAVES = 27.0;
    /** How the finer ripple leans across the image, radians per image width. */
    static final double RIPPLE_FINE_ACROSS = 5.0;
    /** The root of an apparition never comes closer to the cloth than this, metres above the slot. */
    static final double ROOT_FLOOR = 0.001;

    // -- Disturbance of the picture (fragment shader) -------------------------
    /** The air is troubled close to the card: (1 - v) to this power. */
    static final double LOW_POWER = 1.6;
    /** Waves of the shimmer up the image. */
    static final double WAVES = 15.0;
    /** Strength of the finer shimmer. */
    static final double WAVES_FINE = 0.35;
    /** Waves of the finer shimmer up the image. */
    static final double WAVES_FINE_UP = 31.0;
    /** How the finer shimmer leans across the image. */
    static final double WAVES_FINE_ACROSS = 6.0;
    /** Sideways shift of the picture at the top, in image widths. */
    static final double SHIFT_BASE = 0.0004;
    /** Additional shift toward the card. */
    static final double SHIFT_LOW = 0.0050;
    /** Vertical wobble of the picture near the card, in image heights. */
    static final double DROP = 0.0005;
    /** How the vertical wobble varies across the image. */
    static final double DROP_ACROSS = 8.0;
    /** Prismatic fringe: red and blue are read this far out and in, per unit distance from the centre. */
    static final double FRINGE = 0.0009;
    /** Strength of the unsharp mask against the blurred artwork. */
    static final double UNSHARP = 0.4;
    /** Mip bias of the blurred artwork of the unsharp mask. */
    static final double UNSHARP_BIAS = 2.5;

    // -- Echo -------------------------------------------------------------------
    /** Centre the echo is scaled about, across the image. */
    static final double ECHO_CENTRE_U = 0.5;
    /** Centre the echo is scaled about, up the image. */
    static final double ECHO_CENTRE_V = 0.45;
    /** Scale of the echo's texture coordinate (the echo is a little larger). */
    static final double ECHO_SCALE = 0.972;
    /** Sideways drift of the echo. */
    static final double ECHO_DRIFT = 0.004;
    /** Phase of that drift on the clock. */
    static final double ECHO_DRIFT_PHASE = 0.8;
    /** Vertical offset of the echo's texture coordinate. */
    static final double ECHO_DROP = -0.006;
    /** Mip bias of the echo's artwork. */
    static final double ECHO_BIAS = 3.5;
    /** Colour of the echo relative to the tint. */
    static final double[] ECHO_COLOUR = {0.8, 0.95, 1.05};

    // -- Surface ----------------------------------------------------------------
    /** Scan lines up the image. */
    static final double LINES = 72.0;
    /** Lines fade out between these widths of one line in render pixels. */
    static final double LINE_VISIBLE_FROM = 0.22;
    /** Upper end of that fade. */
    static final double LINE_VISIBLE_TO = 0.5;
    /** Depth of a scan line. */
    static final double LINE_DEPTH = 0.045;
    /** Scan lines travel this many line spacings per second. */
    static final double LINE_SPEED = 0.5;
    /** Where the wide aura is thin: the outline and fine detail lie below the first value, none above the second. */
    static final double THIN_FROM = 0.45;
    /** Upper end of the thin range. */
    static final double THIN_TO = 0.95;
    /** Step across the artwork from which the tooled relief takes its slope. */
    static final double TOOLED_STEP_U = 0.0022;
    /** Step up the artwork for the tooled relief. */
    static final double TOOLED_STEP_V = 0.0016;
    /** Strength of the tooled relief in the surface normal. */
    static final double TOOLED = 0.55;
    /** Smallest squared z of the sculpted normal. */
    static final double NORMAL_FLOOR = 0.02;
    /** Exponent of the Fresnel rim. */
    static final double FRESNEL_POWER = 2.4;
    /** Strength of the Fresnel rim. */
    static final double FRESNEL = 0.11;
    /** Exponent of the lamp's glint. */
    static final int GLINT_POWER = 38;
    /** Strength of the glint. */
    static final double GLINT = 0.085;
    /** Colour of the glint relative to the tint. */
    static final double[] GLINT_COLOUR = {0.9, 1.0, 1.05};
    /** The body away from its outline is this hollow. */
    static final double HOLLOW = 0.70;
    /** Share of the body's light that does not depend on how it faces the lens. */
    static final double FACING_BASE = 0.62;
    /** Share that follows the facing. */
    static final double FACING_GAIN = 0.38;
    /** Lift of dark, dyed passages. */
    static final double LIFT = 1.1;
    /** Soft shoulder of the spectral colour. */
    static final double SHOULDER = 1.55;

    // -- Air ----------------------------------------------------------------------
    /** Stretch of the mist up the image. */
    static final double FOG_STRETCH = 1.5;
    /** How the phase of an apparition moves its mist. */
    static final double FOG_PHASE = 0.37;
    /** Density of the thinnest mist. */
    static final double FOG_FLOOR = 0.66;
    /** Scale of the pattern that breaks the image up near the card. */
    static final double BREAKUP_SCALE = 2.3;
    /** Offset of that pattern. */
    static final double BREAKUP_OFFSET = 3.1;
    /** The break-up runs between these values of the pattern. */
    static final double BREAKUP_FROM = 0.25;
    /** Upper end of the break-up. */
    static final double BREAKUP_TO = 0.75;
    /** How much the break-up takes away at the very bottom. */
    static final double BREAKUP = 0.55;
    /** Slow mist: amplitude, coefficient of p.x, of p.y, of the clock, constant, for each of its four waves. */
    static final double[][] DRIFT = {
        {0.34, 5.3, 2.1, 1.0, 0.0},
        {0.27, -3.1, 7.7, -1.0, 1.7},
        {0.21, 9.4, -4.3, 2.0, 0.6},
        {0.18, 1.3, 13.0, -2.0, 4.1},
    };

    // -- Light --------------------------------------------------------------------
    /** Light of the body per unit opacity. */
    static final double GAIN = 1.36;
    /** The far shell is seen through the body this dimly. */
    static final double BACK_SHELL = 0.30;
    /** Share of the body's light that does not depend on the lamp. */
    static final double LAMP_BASE = 0.78;
    /** Share the lamp over the table adds where the surface faces it. */
    static final double LAMP_GAIN = 0.5;
    /** Glow of the outline and fine detail. */
    static final double THIN_GLOW = 0.030;
    /** Glow of the aura around the figure. */
    static final double AURA = 0.028;
    /** Over-bright sums are folded back with this strength. */
    static final double FOLD = 2.6;
    /** Luminance above which the fold sets in. */
    static final double FOLD_KNEE = 0.18;
    /** Opacity of the milky veil of the body. */
    static final double VEIL = 0.14;
    /** Light the veil itself carries. */
    static final double VEIL_LIGHT = 0.012;
    /** The opacity the veil and the spill light are measured against. */
    static final double REFERENCE_OPACITY = 0.66;
    /** A fragment with less light than this in every channel ... */
    static final double DISCARD_LIGHT = 0.0006;
    /** ... and less veil than this is not drawn. */
    static final double DISCARD_VEIL = 0.002;
    /** Rec. 709 luminance weights. */
    static final double LUMA_RED = 0.2126;
    /** Green weight. */
    static final double LUMA_GREEN = 0.7152;
    /** Blue weight. */
    static final double LUMA_BLUE = 0.0722;

    // -- From the manifest ----------------------------------------------------------
    final double opacity;
    final double saturation;
    final double glow;
    final double pane;
    final double[] tint;
    final double[] lamp;
    final double birthDrop;
    final double birthSwell;
    final double dissolveShift;
    final double crestFrom;
    final double crestTo;
    final double front;
    final double seamFrom;
    final double seamTo;
    final double seamWidth;
    final double wobble;
    final double wobbleScale;
    final double skinBody;
    final double skinPresence;
    final double newbornFrom;
    final double newbornTo;
    final double newbornShift;
    final double newbornGain;
    final double rippleBirth;
    final double rippleDissolve;
    final double edgeLeft;
    final double edgeRight;
    final double edgeTop;
    final double zoneFrom;
    final double zoneTo;
    final double letteringGamma;
    final double coverFrom;
    final double coverTo;
    final double unmix;
    final double letteringFloor;
    final double echo;
    final double reliefDepth;
    final double reliefBack;
    final double ownershipEdge;
    final double beamWidth;
    final double beamHeight;
    final double[] beamOffset;
    final int motes;
    final double cardWidth;
    final double cardThickness;

    ApparitionLook(Manifest manifest) {
        this.opacity = manifest.number("apparition.opacity");
        this.saturation = manifest.number("apparition.saturation");
        this.glow = manifest.number("apparition.glow");
        this.pane = manifest.number("apparition.pane");
        this.tint = manifest.numbers("apparition.tint", 3);
        this.lamp = manifest.numbers("apparition.lamp", 3);
        this.birthDrop = manifest.number("apparition.birth.drop");
        this.birthSwell = manifest.number("apparition.birth.swell");
        this.dissolveShift = manifest.number("apparition.dissolve.shift");
        double[] crest = manifest.numbers("apparition.presence.crest", 2);
        this.crestFrom = crest[0];
        this.crestTo = crest[1];
        this.front = manifest.number("apparition.presence.front");
        double[] seam = manifest.numbers("apparition.presence.seam", 2);
        this.seamFrom = seam[0];
        this.seamTo = seam[1];
        this.seamWidth = manifest.number("apparition.presence.seam.width");
        double[] wobbleValues = manifest.numbers("apparition.presence.wobble", 2);
        this.wobble = wobbleValues[0];
        this.wobbleScale = wobbleValues[1];
        double[] skin = manifest.numbers("apparition.presence.skin", 2);
        this.skinBody = skin[0];
        this.skinPresence = skin[1];
        double[] band = manifest.numbers("apparition.newborn.band", 2);
        this.newbornFrom = band[0];
        this.newbornTo = band[1];
        this.newbornShift = manifest.number("apparition.newborn.shift");
        this.newbornGain = manifest.number("apparition.newborn.gain");
        double[] unstable = manifest.numbers("apparition.ripple.unstable", 2);
        this.rippleBirth = unstable[0];
        this.rippleDissolve = unstable[1];
        double[] edge = manifest.numbers("apparition.edge", 3);
        this.edgeLeft = edge[0];
        this.edgeRight = edge[1];
        this.edgeTop = edge[2];
        double[] zone = manifest.numbers("apparition.lettering.zone", 2);
        this.zoneFrom = zone[0];
        this.zoneTo = zone[1];
        this.letteringGamma = manifest.number("apparition.lettering.gamma");
        double[] cover = manifest.numbers("apparition.lettering.cover", 2);
        this.coverFrom = cover[0];
        this.coverTo = cover[1];
        this.unmix = manifest.number("apparition.lettering.unmix");
        this.letteringFloor = manifest.number("apparition.lettering.floor");
        this.echo = manifest.number("apparition.echo");
        this.reliefDepth = manifest.number("apparition.relief.depth");
        this.reliefBack = manifest.number("apparition.relief.back");
        this.ownershipEdge = manifest.number("apparition.ownership.edge");
        double[] beam = manifest.numbers("apparition.beam.size", 2);
        this.beamWidth = beam[0];
        this.beamHeight = beam[1];
        this.beamOffset = manifest.numbers("apparition.beam.offset", 3);
        this.motes = manifest.integer("apparition.motes.count");
        this.cardWidth = manifest.number("card.width");
        this.cardThickness = manifest.number("card.thickness");
    }
}
