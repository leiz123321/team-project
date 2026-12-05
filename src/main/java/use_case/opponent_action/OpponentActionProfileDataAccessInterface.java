package use_case.opponent_action;

import entity.BotProfile;
import entity.strategy.BotStrategyFactory;

/**
 * Provides the current playing style for the computer opponent's turn.
 */
public interface OpponentActionProfileDataAccessInterface {

    /**
     * Returns the computer opponent's current profile.
     *
     * @return the stored profile, or the default profile if none is stored;
     * never null
     */
    BotProfile load();

    /**
     * Reads the saved settings for play, using the balanced style if the settings are unavailable.
     */
    default BotProfile loadForPlay() {
        try {
            BotProfile profile = load();
            if (profile != null) {
                return profile;
            }
        } catch (RuntimeException exception) {
            // A missing or unreadable profile must not prevent a hand from being played.
        }
        return new BotProfile(BotStrategyFactory.STYLE_BALANCED, 0.5);
    }
}
