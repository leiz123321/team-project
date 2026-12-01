package view.stage;

/**
 * The state of one apparition in one frame, as the stage tracks it. The
 * compositor refills these objects every frame; a renderer must not keep
 * them.
 */
public final class ApparitionState {
    private Stage.Slot slot;
    private String cardId;
    private double age;
    private double birth;
    private double dissolve;
    private double highlight;
    private double gain;
    private double flicker;

    ApparitionState() {
    }

    void set(Stage.Slot newSlot, String newCardId, double newAge, double newBirth, double newDissolve,
             double newHighlight, double newGain, double newFlicker) {
        this.slot = newSlot;
        this.cardId = newCardId;
        this.age = newAge;
        this.birth = newBirth;
        this.dissolve = newDissolve;
        this.highlight = newHighlight;
        this.gain = newGain;
        this.flicker = newFlicker;
    }

    /**
     * The slot the apparition stands above.
     *
     * @return the slot
     */
    public Stage.Slot slot() {
        return this.slot;
    }

    /**
     * The card whose figure the apparition shows.
     *
     * @return a face id, for example {@code KH}
     */
    public String cardId() {
        return this.cardId;
    }

    /**
     * Seconds since the apparition began to rise.
     *
     * @return the age, 0 or more
     */
    public double age() {
        return this.age;
    }

    /**
     * Birth progress: the smoothstep envelope over the manifest's
     * {@code apparition.birth} seconds.
     *
     * @return 0 when it begins to rise, 1 when it stands
     */
    public double birth() {
        return this.birth;
    }

    /**
     * Dissolve progress: linear over the manifest's {@code apparition.dissolve} seconds.
     *
     * @return 0 while it stands, 1 when it is gone
     */
    public double dissolve() {
        return this.dissolve;
    }

    /**
     * Presence of the apparition: {@code birth * (1 - dissolve)}.
     *
     * @return the strength, 0..1
     */
    public double strength() {
        return this.birth * (1 - this.dissolve);
    }

    /**
     * Highlight at the showdown.
     *
     * @return 1 for a winner fully brightened, -1 for an apparition fully
     *         sunk back while others win, 0 when nothing is highlighted
     */
    public double highlight() {
        return this.highlight;
    }

    /**
     * The brightness factor that follows from the highlight; the physical
     * layer scales the spill light by it.
     *
     * @return 1 normally, more for a winner, about a half for the others
     */
    public double gain() {
        return this.gain;
    }

    /**
     * The flicker of the apparition's signal in this frame, including the
     * flutter while it is born; the physical layer scales the spill light by
     * the same value.
     *
     * @return the flicker factor
     */
    public double flicker() {
        return this.flicker;
    }
}
