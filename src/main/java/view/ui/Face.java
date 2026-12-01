package view.ui;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;

/**
 * The cuts of Cormorant Garamond that ship with the game. The "lining" cuts
 * have figures of one height and one width, and are used for every number.
 *
 * <p>Each cut is read from the classpath once, when this enum is loaded.
 */
public enum Face {

    /** The regular weight. */
    REGULAR("CormorantGaramond-Regular"),

    /** The medium weight, for display capitals. */
    MEDIUM("CormorantGaramond-Medium"),

    /** The semibold weight, for labels in letter-spaced capitals. */
    SEMIBOLD("CormorantGaramond-SemiBold"),

    /** The bold weight. */
    BOLD("CormorantGaramond-Bold"),

    /** The italic. */
    ITALIC("CormorantGaramond-Italic"),

    /** The medium italic, for captions and other prose. */
    MEDIUM_ITALIC("CormorantGaramond-MediumItalic"),

    /** The regular weight with lining figures. */
    LINING_REGULAR("CormorantGaramondLining-Regular"),

    /** The medium weight with lining figures, for amounts. */
    LINING_MEDIUM("CormorantGaramondLining-Medium"),

    /** The semibold weight with lining figures, for labels that contain numbers. */
    LINING_SEMIBOLD("CormorantGaramondLining-SemiBold"),

    /** The bold weight with lining figures. */
    LINING_BOLD("CormorantGaramondLining-Bold");

    private static final String DIRECTORY = "/fonts/";
    private static final String EXTENSION = ".ttf";

    private final Font base;

    Face(String fileName) {
        this.base = read(DIRECTORY + fileName + EXTENSION);
    }

    /**
     * Returns this cut as a font of size 1, to derive the sizes in use from.
     */
    public Font base() {
        return this.base;
    }

    /**
     * Reads a font file from the classpath. A file that is missing or cannot
     * be read does not stop the game: the platform's serif face stands in.
     */
    private static Font read(String resource) {
        Font font = new Font(Font.SERIF, Font.PLAIN, 1);
        try (InputStream stream = Face.class.getResourceAsStream(resource)) {
            if (stream != null) {
                font = Font.createFont(Font.TRUETYPE_FONT, stream);
            }
        }
        catch (IOException | FontFormatException exception) {
            font = new Font(Font.SERIF, Font.PLAIN, 1);
        }
        return font;
    }
}
