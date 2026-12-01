package view;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

import view.stage.Apparitions;
import view.stage.FrameState;
import view.stage.Stage;
import view.stage.StageRenderer;

/**
 * Paints the stage as it is at this moment, without a window. In a window the
 * stage's own panel renders the table on a thread of its own, frame after
 * frame; a tool that paints the game screen into a picture has no window and
 * no time to wait, so it gets the frame from here: rendered on the spot, by
 * the same compositor, from the same state, and laid into the same rectangle
 * in the same way.
 *
 * <p>The compositor is created when the first still is asked for and let go
 * with {@link #close()}.
 */
final class StageStill implements AutoCloseable {
    private static final int MOST_THREADS = 8;

    private final Stage stage;
    private StageRenderer renderer;
    private FrameState frame;
    private BufferedImage picture;

    /**
     * Creates a painter of stills of a stage.
     *
     * @param stage the stage
     */
    StageStill(Stage stage) {
        this.stage = stage;
    }

    /**
     * Renders the stage as it is now and draws it.
     *
     * @param graphics where to draw; it is left as it was
     * @param area the rectangle the frame fills, in the units of the
     *        graphics context
     * @param width the width of the component, which is cleared to black
     * @param height the height of the component
     */
    void paint(Graphics2D graphics, Rectangle2D area, int width, int height) {
        if (this.renderer == null) {
            int threads = Math.max(1, Math.min(MOST_THREADS, Runtime.getRuntime().availableProcessors()));
            this.renderer = new StageRenderer(this.stage.pack(), threads);
            this.renderer.setApparitionRenderer(new Apparitions(this.stage.pack()));
            this.frame = new FrameState(this.stage.pack());
            this.picture = new BufferedImage(this.stage.pack().width(), this.stage.pack().height(),
                    BufferedImage.TYPE_INT_RGB);
        }
        this.stage.capture(this.frame);
        this.renderer.render(this.frame, ((DataBufferInt) this.picture.getRaster().getDataBuffer()).getData());
        Graphics2D context = (Graphics2D) graphics.create();
        try {
            context.setColor(Color.BLACK);
            context.fillRect(0, 0, width, height);
            context.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            context.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            context.drawImage(this.picture, (int) Math.round(area.getX()), (int) Math.round(area.getY()),
                    (int) Math.round(area.getWidth()), (int) Math.round(area.getHeight()), null);
        }
        finally {
            context.dispose();
        }
    }

    /**
     * Lets the compositor go. The next still creates a new one.
     */
    @Override
    public void close() {
        if (this.renderer != null) {
            this.renderer.close();
            this.renderer = null;
            this.frame = null;
            this.picture = null;
        }
    }
}
