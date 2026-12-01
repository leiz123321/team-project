package view.stage;

/**
 * Easing of the stage's motions. Paper and clay start quickly and take long
 * to settle, so the curves are asymmetric: {@code 1 - (1 - p^a)^b}. With
 * {@code a = 1} the motion starts at full speed (a card flicked off the
 * deck); with {@code a > 1} it starts from rest (a card lying in its slot
 * that is picked up). A larger {@code b} makes the settle longer.
 */
public final class Easing {
    private Easing() {
    }

    /**
     * The settle curve.
     *
     * @param progress the fraction of the duration that has passed; clamped to 0..1
     * @param attack the exponent {@code a}: 1 starts at full speed, more starts from rest
     * @param settle the exponent {@code b}: how long the motion takes to come to rest
     * @return the fraction of the way travelled, 0..1
     */
    public static double settle(double progress, double attack, double settle) {
        double p = ColorMath.clamp01(progress);
        double start = attack == 1 ? p : Math.pow(p, attack);
        return 1 - Math.pow(1 - start, settle);
    }
}
