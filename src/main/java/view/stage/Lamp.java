package view.stage;

/**
 * The key lamp over the table, as the manifest records it (a three.js spot
 * light). Settled cards and chips carry their lighting baked into their
 * sprites; this model only says how much brighter or darker the same surface
 * is somewhere else or turned another way, so that things in motion change
 * with the pool of light they cross.
 */
public final class Lamp {
    private static final int VECTOR_VALUES = 3;
    private static final double MIN_FALLOFF_DIVISOR = 0.01;
    /**
     * Share of the light that reaches a surface whatever way it faces (the
     * room's fill and bounce). Not in the manifest, which records the key
     * lamp only; it keeps the far side of a turning card from going black.
     */
    private static final double AMBIENT_SHARE = 0.08;

    private final double[] position;
    private final double[] direction;
    private final double coneCos;
    private final double penumbraCos;
    private final double distance;
    private final double decay;

    /**
     * Reads the lamp from the manifest.
     *
     * @param manifest the pack manifest
     */
    public Lamp(Manifest manifest) {
        this.position = manifest.numbers("lamp.position", VECTOR_VALUES);
        this.direction = manifest.numbers("lamp.direction", VECTOR_VALUES);
        double angle = manifest.number("lamp.angle");
        this.coneCos = manifest.number("lamp.cos");
        this.penumbraCos = Math.cos(angle * (1 - manifest.number("lamp.penumbra")));
        this.distance = manifest.number("lamp.distance");
        this.decay = manifest.number("lamp.decay");
    }

    /**
     * Relative irradiance of a surface point: cone and distance falloff of
     * the lamp times the cosine of the angle of incidence, plus the ambient
     * share. Only ratios of this value are meaningful.
     *
     * @param x world x of the point
     * @param y world y of the point
     * @param z world z of the point
     * @param nx x of the unit surface normal
     * @param ny y of the unit surface normal
     * @param nz z of the unit surface normal
     * @return the relative irradiance
     */
    public double irradiance(double x, double y, double z, double nx, double ny, double nz) {
        double lx = this.position[0] - x;
        double ly = this.position[1] - y;
        double lz = this.position[2] - z;
        double d = Math.sqrt(lx * lx + ly * ly + lz * lz);
        lx /= d;
        ly /= d;
        lz /= d;
        // Cosine between the ray from the lamp to the point and the lamp's axis.
        double angleCos = -(lx * this.direction[0] + ly * this.direction[1] + lz * this.direction[2]);
        double cone = ColorMath.smoothstep(this.coneCos, this.penumbraCos, angleCos);
        double falloff = 1 / Math.max(Math.pow(d, this.decay), MIN_FALLOFF_DIVISOR);
        if (this.distance > 0) {
            double ratio = d / this.distance;
            double cut = ColorMath.clamp01(1 - ratio * ratio * ratio * ratio);
            falloff *= cut * cut;
        }
        double facing = Math.max(0, nx * lx + ny * ly + nz * lz);
        return cone * falloff * (AMBIENT_SHARE + (1 - AMBIENT_SHARE) * facing);
    }

    /**
     * Relative irradiance of a point of a surface that faces straight up.
     *
     * @param x world x of the point
     * @param y world y of the point
     * @param z world z of the point
     * @return the relative irradiance
     */
    public double irradianceUp(double x, double y, double z) {
        return irradiance(x, y, z, 0, 1, 0);
    }
}
