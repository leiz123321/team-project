package data_access.llm;

import java.util.List;
import java.util.Properties;

/** The wire protocol and startup defaults for each supported poker opponent service. */
public abstract class LlmProvider implements LlmApi {
    private final String id;
    private final String displayName;
    private final String baseUrl;
    private final String defaultModel;
    private final List<String> keyVariables;

    protected LlmProvider(String id, String displayName, String baseUrl,
                          String defaultModel, String... keyVariables) {
        this.id = id;
        this.displayName = displayName;
        this.baseUrl = baseUrl;
        this.defaultModel = defaultModel;
        this.keyVariables = List.of(keyVariables);
    }

    /** Stable identifier used for configuration and credential storage. */
    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    String baseUrl() {
        return baseUrl;
    }

    String defaultModel() {
        return defaultModel;
    }

    /** Providers may supply a fallback for configurations written before provider namespacing. */
    String legacyProperty(Properties properties, String name) {
        return null;
    }

    String keyMarkerName() {
        return id + "-api-key.saved";
    }

    /** Environment variables in descending priority. */
    List<String> keyVariables() {
        return keyVariables;
    }
}
