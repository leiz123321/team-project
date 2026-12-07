package data_access.llm;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONStringer;

import entity.ActionType;
import use_case.opponent_action.OpponentUnavailableException;

/**
 * The wire format of the Anthropic Messages API: where to post, which headers
 * to send, what the request body looks like, and how to find the model's
 * answer in the reply.
 *
 * <p>The request asks for a structured output: it carries a JSON schema, and
 * the service then only lets the model answer with a JSON object that fits
 * it. The schema lists the action types that are legal this turn, so an
 * answer from this service cannot name an illegal one. The model's thinking
 * is kept short ({@value #EFFORT} effort), because a person is waiting for
 * the opponent to act.
 */
final class AnthropicApi extends LlmProvider {
    private static final String PATH = "/v1/messages";
    private static final String API_VERSION = "2026-10-21";

    /**
     * The most tokens the model may produce. The answer itself needs far
     * fewer, but on the current models any thinking before the answer counts
     * too, and an answer cut off by the limit is lost.
     */
    private static final int MAX_TOKENS = 1024;
    private static final String EFFORT = "low";

    private static final String STOPPED_BY_REFUSAL = "refusal";
    private static final String STOPPED_BY_LIMIT = "max_tokens";
    private static final String TEXT_BLOCK = "text";

    AnthropicApi() {
        super("anthropic", "Anthropic", LlmSettings.DEFAULT_BASE_URL, LlmSettings.DEFAULT_MODEL,
                LlmSettings.API_KEY_VARIABLE);
    }

    @Override
    String legacyProperty(Properties properties, String name) {
        return properties.getProperty(name);
    }

    @Override
    String keyMarkerName() {
        return "api-key.saved";
    }

    /**
     * Returns the address requests are posted to.
     *
     * @param baseUrl the root address of the service, without a slash at the end
     * @param model the model name, which Anthropic takes in the body
     * @return the address of the Messages API
     */
    @Override
    public String endpoint(String baseUrl, String model) {
        return baseUrl + PATH;
    }

    /**
     * Returns the headers of a request.
     *
     * @param apiKey the API key
     * @return the headers, by name
     */
    @Override
    public Map<String, String> headers(String apiKey) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("content-type", "application/json");
        headers.put("anthropic-version", API_VERSION);
        headers.put("x-api-key", apiKey);
        return headers;
    }

    /**
     * Writes the body of a request for one decision.
     *
     * @param model the name of the model to ask
     * @param systemPrompt the system prompt
     * @param userMessage the description of the turn
     * @param legalActionTypes the action types the answer may name; at least one
     * @return the body, a JSON text
     */
    @Override
    public String requestBody(String model, String systemPrompt, String userMessage,
                              List<ActionType> legalActionTypes) {
        JSONStringer body = new JSONStringer();
        body.object();
        body.key("model").value(model);
        body.key("max_tokens").value(MAX_TOKENS);
        body.key("system").value(systemPrompt);
        body.key("messages").array();
        body.object().key("role").value("user").key("content").value(userMessage).endObject();
        body.endArray();
        body.key("output_config").object();
        body.key("effort").value(EFFORT);
        body.key("format").object().key("type").value("json_schema").key("schema");
        body.value(LlmDecisionSchema.forTurn(legalActionTypes));
        body.endObject();
        body.endObject();
        body.endObject();
        return body.toString();
    }

    /**
     * Finds the model's answer in a reply.
     *
     * @param reply the reply of the service
     * @return the text the model wrote
     * @throws OpponentUnavailableException if the service reported an error,
     *         the reply cannot be read, the model declined to answer, its
     *         answer was cut off, or it wrote nothing
     */
    @Override
    public String answerText(LlmHttpReply reply) throws OpponentUnavailableException {
        JSONObject message = reply.readMessage();
        String stopReason = message.optString("stop_reason", "");
        if (STOPPED_BY_REFUSAL.equals(stopReason)) {
            throw new OpponentUnavailableException("The model declined to answer.");
        }
        if (STOPPED_BY_LIMIT.equals(stopReason)) {
            throw new OpponentUnavailableException("The model's answer was cut off.");
        }
        JSONArray content = message.optJSONArray("content");
        if (content == null) {
            throw new OpponentUnavailableException("The LLM service sent a "
                    + "reply without an answer in it.");
        }
        // The answer is found by its type, not its position: thinking blocks may come before it.
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < content.length(); i++) {
            JSONObject block = content.optJSONObject(i);
            if (block != null && TEXT_BLOCK.equals(block.optString("type", ""))) {
                text.append(block.optString(TEXT_BLOCK, ""));
            }
        }
        if (text.toString().isBlank()) {
            throw new OpponentUnavailableException("The model wrote no answer.");
        }
        return text.toString();
    }
}
