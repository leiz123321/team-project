package data_access.llm;

/**
 * An optional persistent credential for the LLM opponent. Store failures use sanitized exceptions.
 */
interface SavedApiKeyStore {
    /**
     * Returns a caller-owned key, or an empty array when there is no saved key.
     */
    char[] load();

    /**
     * Saves or replaces the credential. The caller retains ownership of the input.
     */
    void save(char[] key);

    /**
     * Removes this application's credential if present.
     */
    void delete();
}
