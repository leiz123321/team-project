package view.stage;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Typed access to a flat {@code key=value} manifest of the asset pack
 * ({@code stage.properties} and the reference descriptions). A missing key is
 * an error that names the key, so a pack that does not match the code fails
 * loudly instead of rendering something slightly wrong.
 */
public final class Manifest {
    private static final String LIST_SEPARATOR = ",";
    private static final int RECTANGLE_VALUES = 4;

    private final Properties properties;
    private final String source;

    private Manifest(Properties properties, String source) {
        this.properties = properties;
        this.source = source;
    }

    /**
     * Reads a manifest from the classpath.
     *
     * @param resource the absolute resource path, for example {@code /stage/stage.properties}
     * @return the manifest
     * @throws IllegalStateException if the resource is missing or unreadable
     */
    public static Manifest load(String resource) {
        Properties properties = new Properties();
        try (InputStream in = Manifest.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("manifest not found on the classpath: " + resource);
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        }
        catch (IOException e) {
            throw new IllegalStateException("cannot read manifest " + resource, e);
        }
        return new Manifest(properties, resource);
    }

    /**
     * Whether the manifest defines a key.
     *
     * @param key the key
     * @return true if the key is present
     */
    public boolean has(String key) {
        return this.properties.containsKey(key);
    }

    /**
     * The text value of a key.
     *
     * @param key the key
     * @return the trimmed value
     * @throws IllegalStateException if the key is missing
     */
    public String text(String key) {
        String value = this.properties.getProperty(key);
        if (value == null) {
            throw new IllegalStateException("manifest key missing in " + this.source + ": " + key);
        }
        return value.trim();
    }

    /**
     * The text value of a key, or a fallback if the key is absent.
     *
     * @param key the key
     * @param fallback the value to return when the key is missing
     * @return the trimmed value or the fallback
     */
    public String text(String key, String fallback) {
        String value = this.properties.getProperty(key);
        return value == null ? fallback : value.trim();
    }

    /**
     * The comma separated items of a key.
     *
     * @param key the key
     * @return the trimmed items; empty if the value is blank
     */
    public String[] list(String key) {
        String value = text(key);
        if (value.isEmpty()) {
            return new String[0];
        }
        String[] items = value.split(LIST_SEPARATOR);
        for (int i = 0; i < items.length; i++) {
            items[i] = items[i].trim();
        }
        return items;
    }

    /**
     * The numbers of a comma separated key.
     *
     * @param key the key
     * @return the values
     */
    public double[] numbers(String key) {
        String[] items = list(key);
        double[] values = new double[items.length];
        for (int i = 0; i < items.length; i++) {
            try {
                values[i] = Double.parseDouble(items[i]);
            }
            catch (NumberFormatException e) {
                throw new IllegalStateException("manifest key " + key + " in " + this.source
                        + " is not numeric: " + items[i], e);
            }
        }
        return values;
    }

    /**
     * The numbers of a key that must hold exactly {@code count} values.
     *
     * @param key the key
     * @param count the number of values expected
     * @return the values
     */
    public double[] numbers(String key, int count) {
        double[] values = numbers(key);
        if (values.length != count) {
            throw new IllegalStateException("manifest key " + key + " in " + this.source + " holds "
                    + values.length + " values, expected " + count);
        }
        return values;
    }

    /**
     * The single number of a key.
     *
     * @param key the key
     * @return the value
     */
    public double number(String key) {
        return numbers(key, 1)[0];
    }

    /**
     * The single whole number of a key.
     *
     * @param key the key
     * @return the value
     */
    public int integer(String key) {
        return (int) Math.round(number(key));
    }

    /**
     * A rectangle stored as {@code x,y,width,height} in whole pixels.
     *
     * @param key the key
     * @return the four values
     */
    public int[] rectangle(String key) {
        double[] values = numbers(key, RECTANGLE_VALUES);
        int[] rectangle = new int[RECTANGLE_VALUES];
        for (int i = 0; i < RECTANGLE_VALUES; i++) {
            rectangle[i] = (int) Math.round(values[i]);
        }
        return rectangle;
    }

    /**
     * Where this manifest was read from, for messages.
     *
     * @return the resource path
     */
    public String source() {
        return this.source;
    }
}
