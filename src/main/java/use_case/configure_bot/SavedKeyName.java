package use_case.configure_bot;

/** A display name used to identify a saved provider credential. */
public final class SavedKeyName {
    private static final int MAX_LENGTH = 64;

    private SavedKeyName() {
    }

    /** Returns the trimmed name, rejecting empty, overlong, and non-printing labels. */
    public static String normalize(String name) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.codePointCount(0, trimmed.length()) > MAX_LENGTH
                || name.codePoints().anyMatch(SavedKeyName::isNonPrinting)) {
            throw new IllegalArgumentException("Enter a name of 1 to 64 printable characters.");
        }
        return trimmed;
    }

    private static boolean isNonPrinting(int codePoint) {
        int type = Character.getType(codePoint);
        return Character.isISOControl(codePoint) || type == Character.FORMAT || type == Character.SURROGATE
                || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR;
    }
}
