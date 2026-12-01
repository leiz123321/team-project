package view.ui;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;

/**
 * Reads the pictures that ship with the game from the classpath, once each,
 * and scales them down without the shimmer that a single large step leaves.
 */
public final class Pictures {
    private static final Map<String, BufferedImage> LOADED = new ConcurrentHashMap<>();
    private static final BufferedImage MISSING = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);

    private Pictures() {
    }

    /**
     * Returns a picture from the classpath.
     *
     * @param resource the path of the picture, starting with a slash
     * @return the picture, or null if there is no such picture or it cannot
     *         be read
     */
    public static BufferedImage load(String resource) {
        BufferedImage image = LOADED.computeIfAbsent(resource, Pictures::read);
        if (image == MISSING) {
            image = null;
        }
        return image;
    }

    /**
     * Returns a smaller copy of a picture. The picture is halved as often as
     * needed and then brought to the exact size, so that every pixel of the
     * original contributes to the copy.
     *
     * @param source the picture
     * @param width the width of the copy, in pixels
     * @param height the height of the copy, in pixels
     * @return a new picture of that size, without transparency
     */
    public static BufferedImage scaled(BufferedImage source, int width, int height) {
        int targetWidth = Math.max(1, width);
        int targetHeight = Math.max(1, height);
        BufferedImage current = source;
        while (current.getWidth() / 2 >= targetWidth && current.getHeight() / 2 >= targetHeight) {
            current = resample(current, current.getWidth() / 2, current.getHeight() / 2);
        }
        return resample(current, targetWidth, targetHeight);
    }

    private static BufferedImage resample(BufferedImage source, int width, int height) {
        BufferedImage copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = copy.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return copy;
    }

    private static BufferedImage read(String resource) {
        BufferedImage image = MISSING;
        URL url = Pictures.class.getResource(resource);
        if (url != null) {
            try {
                BufferedImage read = ImageIO.read(url);
                if (read != null) {
                    image = read;
                }
            }
            catch (IOException exception) {
                image = MISSING;
            }
        }
        return image;
    }
}
