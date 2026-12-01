package view.stage;

import java.util.Arrays;

/**
 * The lamps of the apparitions in one frame, as the physical layer needs
 * them: for every slot how strongly its apparition's lamp burns (0 if no
 * apparition stands there) and how that apparition stands, because the lamp
 * of a bust hangs lower than that of a full figure and every layer of light
 * in the pack exists once per kind.
 */
final class SpillLamps {
    private final double[] strength;
    private final int[] kind;

    SpillLamps(int slots) {
        this.strength = new double[slots];
        this.kind = new int[slots];
    }

    /** Puts every lamp out. */
    void clear() {
        Arrays.fill(this.strength, 0);
        Arrays.fill(this.kind, StagePack.KIND_FIGURE);
    }

    /**
     * Lights the lamp of a slot's apparition.
     *
     * @param slot the slot index
     * @param newStrength the factor its layers are scaled by
     * @param newKind how the apparition stands
     */
    void set(int slot, double newStrength, int newKind) {
        this.strength[slot] = newStrength;
        this.kind[slot] = newKind;
    }

    /**
     * Number of slots.
     *
     * @return the count
     */
    int count() {
        return this.strength.length;
    }

    /**
     * The factor the layers lit by a slot's lamp are scaled by.
     *
     * @param slot the slot index
     * @return the strength; 0 if no apparition stands there
     */
    double strength(int slot) {
        return this.strength[slot];
    }

    /**
     * How the apparition that owns a slot's lamp stands.
     *
     * @param slot the slot index
     * @return {@link StagePack#KIND_FIGURE} or {@link StagePack#KIND_BUST}
     */
    int kind(int slot) {
        return this.kind[slot];
    }
}
