package view.stage;

/**
 * The apparition renderer that draws nothing: the table without its ghosts.
 * The light the apparitions spill on their cards and the felt is part of the
 * physical layer and is still there.
 */
public final class NoApparitions implements ApparitionRenderer {
    @Override
    public void render(ApparitionFrame frame) {
        // Nothing stands above the cards.
    }
}
