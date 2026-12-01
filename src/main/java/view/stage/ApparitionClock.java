package view.stage;

/**
 * The clock formulas of the apparitions, as the manifest documents them and
 * the 3D runtime ({@code src/mirage.js}) evaluates them. Every term is a
 * function of the stage clock wrapped to the apparition period, so a frame at
 * clock {@code t} matches the 3D project's frame at {@code t}.
 */
public final class ApparitionClock {
    private static final double FLICKER_BASE = 0.95;
    private static final double FLICKER_SLOW = 0.035;
    private static final double FLICKER_SLOW_RATE = 3;
    private static final double FLICKER_SLOW_PHASE = 2;
    private static final double FLICKER_FAST = 0.015;
    private static final double FLICKER_FAST_RATE = 7;
    private static final double FLICKER_FAST_OFFSET = 1.3;
    private static final double FLICKER_DIP = 0.10;
    private static final double FLICKER_DIP_PHASE = 3;
    private static final double FLICKER_DIP_SHARPNESS = 18;
    private static final double SWAY_PHASE = 1.3;
    private static final double TAU = 2 * Math.PI;

    private final double period;
    private final double floatAmplitude;
    private final double swayAmplitude;
    private final double birthFlutter;
    private final double birthFlutterRate;

    /**
     * Reads the clock constants from the manifest.
     *
     * @param manifest the pack manifest
     */
    public ApparitionClock(Manifest manifest) {
        this.period = manifest.number("apparition.period");
        this.floatAmplitude = manifest.number("apparition.float.amplitude");
        this.swayAmplitude = manifest.number("apparition.sway");
        double[] flutter = manifest.numbers("apparition.birth.flicker", 2);
        this.birthFlutter = flutter[0];
        this.birthFlutterRate = flutter[1];
    }

    /**
     * Wraps the stage clock to the apparition period.
     *
     * @param time the stage clock in seconds
     * @return the time within the period, 0 inclusive to period exclusive
     */
    public double wrap(double time) {
        return ((time % this.period) + this.period) % this.period;
    }

    /**
     * Brightness of the unstable signal of a steady apparition; it scales the
     * apparition and the light it spills.
     *
     * @param time the stage clock in seconds
     * @param phase the apparition's phase offset
     * @return the flicker factor, about 0.8 to 1
     */
    public double flicker(double time, double phase) {
        double clock = wrap(time) * TAU / this.period + phase;
        return FLICKER_BASE
                + FLICKER_SLOW * Math.sin(FLICKER_SLOW_RATE * clock + phase * FLICKER_SLOW_PHASE)
                + FLICKER_FAST * Math.sin(FLICKER_FAST_RATE * clock + FLICKER_FAST_OFFSET)
                - FLICKER_DIP * Math.pow(Math.max(0, Math.sin(clock + phase * FLICKER_DIP_PHASE)),
                        FLICKER_DIP_SHARPNESS);
    }

    /**
     * The flicker of an apparition that may still be rising: while it is
     * being born the signal also flutters quickly.
     *
     * @param time the stage clock in seconds
     * @param phase the apparition's phase offset
     * @param age seconds since the apparition began to rise
     * @param birth its birth progress, 0..1
     * @return the flicker factor
     */
    public double flicker(double time, double phase, double age, double birth) {
        return flicker(time, phase)
                * (1 + (1 - birth) * this.birthFlutter * Math.sin(age * this.birthFlutterRate + phase));
    }

    /**
     * How far a steady apparition floats above its rest height.
     *
     * @param time the stage clock in seconds
     * @param phase the apparition's phase offset
     * @return the offset in metres
     */
    public double floatOffset(double time, double phase) {
        return this.floatAmplitude * Math.sin(wrap(time) * TAU / this.period + phase);
    }

    /**
     * How far an apparition is turned about the vertical axis.
     *
     * @param time the stage clock in seconds
     * @param phase the apparition's phase offset
     * @return the angle in radians
     */
    public double sway(double time, double phase) {
        return this.swayAmplitude * Math.sin(wrap(time) * TAU / this.period + phase * SWAY_PHASE);
    }
}
