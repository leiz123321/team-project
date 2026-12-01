package view.stage;

/**
 * The seam between the physical table and the apparitions. Once per frame,
 * after the room (plate, cards, chips, spill light, things in motion) has
 * been composed in linear light, the compositor hands a renderer the frame's
 * {@link ApparitionFrame}: which slots have an apparition and in what state,
 * the stage clock, the room to look at, and a layer to write premultiplied
 * linear light and veil into. The compositor then lays that layer over the
 * room, {@code out = room(x + bend) * (1 - veil) + light}, and applies the
 * display transform.
 *
 * <p>A renderer must be a pure function of the frame it is given (no wall
 * clock, no state carried from frame to frame that changes the picture), and
 * must call {@link ApparitionFrame#touch} for every rectangle it writes.
 */
public interface ApparitionRenderer {
    /**
     * Draws the apparitions of one frame into {@link ApparitionFrame#light()}.
     *
     * @param frame the frame to draw
     */
    void render(ApparitionFrame frame);
}
