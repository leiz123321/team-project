package data_access;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.json.JSONException;
import org.json.JSONObject;

import entity.BotProfile;
import entity.strategy.BotStrategyFactory;
import use_case.configure_bot.ConfigureBotDataAccessInterface;
import use_case.opponent_action.OpponentActionProfileDataAccessInterface;

/**
 * Shares the saved settings between the settings screen and the poker table.
 */
public class FileBotProfileDataAccessObject implements ConfigureBotDataAccessInterface,
        OpponentActionProfileDataAccessInterface {
    private static final BotProfile DEFAULT_PROFILE =
            new BotProfile(BotStrategyFactory.STYLE_BALANCED, 0.5);
    private final Path file;
    private BotProfile profile = DEFAULT_PROFILE;

    public FileBotProfileDataAccessObject(Path file) {
        if (file == null || file.getFileName() == null) {
            throw new IllegalArgumentException("file must name a file");
        }
        this.file = file.toAbsolutePath();
    }

    @Override
    public synchronized void save(BotProfile botProfile) {
        if (botProfile == null) {
            throw new IllegalArgumentException("profile must not be null");
        }
        JSONObject data = new JSONObject();
        data.put("styleName", botProfile.getStyleName());
        data.put("aggression", botProfile.getAggression());
        try {
            Files.createDirectories(file.getParent());
            Path temp = Files.createTempFile(file.getParent(), "bot-profile-", ".tmp");
            try {
                Files.writeString(temp, data.toString());
                try {
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException exception) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not save the opponent settings", exception);
        }
        profile = botProfile;
    }

    @Override
    public synchronized BotProfile load() {
        try {
            JSONObject data = new JSONObject(Files.readString(file));
            profile = new BotProfile(data.getString("styleName"),
                    data.getDouble("aggression"));
        } catch (NoSuchFileException exception) {
            profile = DEFAULT_PROFILE;
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not read the opponent settings", exception);
        } catch (JSONException | IllegalArgumentException exception) {
            throw new IllegalStateException("Invalid opponent settings", exception);
        }
        return profile;
    }

    @Override
    public void read() {
        load();
    }

    @Override
    public synchronized String getStyleName() {
        return profile.getStyleName();
    }

    @Override
    @Deprecated
    public synchronized int getAggression() {
        return (int) profile.getAggression();
    }

}
