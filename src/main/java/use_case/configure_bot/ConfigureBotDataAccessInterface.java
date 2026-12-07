package use_case.configure_bot;

import entity.BotProfile;

/**
 * The DAO interface for the Configure Bot Use Case.
 */
public interface ConfigureBotDataAccessInterface {
    /**
     * Updates the system to record the bot settings.
     *
     * @param botProfile the profile to be updated
     */
    void save(BotProfile botProfile);

    /**
     * Reads the data from file.
     */
    void read();

    /**
     * Returns the style name from file.
     */
    String getStyleName();

    /**
     * Returns the aggression from file.
     *
     * @deprecated This integer accessor truncates fractional aggression. Use
     *     {@link #load()} and {@link BotProfile#getAggression()}.
     */
    @Deprecated
    int getAggression();

    /**
     * Reads a profile. Stores that support fractions should override this method.
     */
    default BotProfile load() {
        read();
        return new BotProfile(getStyleName(), getAggression());
    }
}
