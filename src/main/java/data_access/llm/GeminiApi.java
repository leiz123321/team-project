package data_access.llm;

import java.util.List;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import entity.ActionType;
import use_case.opponent_action.OpponentUnavailableException;

/** The Gemini Developer API's generateContent protocol. */
final class GeminiApi extends LlmProvider {
    private static final String MODEL_PREFIX = "models/";
    private static final int MAX_OUTPUT_TOKENS = 1024;

    GeminiApi() {
        super("gemini", "Gemini",
                "https://generativelanguage.googleapis.com", "gemini-3.5-flash-lite",
                "GOOGLE_API_KEY", "GEMINI_API_KEY");
    }

    @Override
    public String endpoint(String baseUrl, String model) {
        String id = model.startsWith(MODEL_PREFIX) ? model.substring(MODEL_PREFIX.length()) : model;
        if (!id.matches("[A-Za-z0-9][A-Za-z0-9._-]*")) {
            throw new IllegalArgumentException("Invalid Gemini model identifier.");
        }
        return baseUrl + "/v1beta/models/" + id + ":generateContent";
    }

    @Override
    public Map<String, String> headers(String apiKey) {
        return Map.of("content-type", "application/json", "x-goog-api-key", apiKey);
    }

    @Override
    public String requestBody(String model, String systemPrompt, String userMessage,
                              List<ActionType> legalActionTypes) {
        JSONObject system = new JSONObject().put("parts", List.of(Map.of("text", systemPrompt)));
        JSONObject user = new JSONObject().put("role", "user")
                .put("parts", List.of(Map.of("text", userMessage)));
        JSONObject textFormat = new JSONObject()
                .put("mimeType", "APPLICATION_JSON")
                .put("schema", LlmDecisionSchema.forTurn(legalActionTypes));
        JSONObject config = new JSONObject()
                .put("maxOutputTokens", MAX_OUTPUT_TOKENS)
                .put("responseFormat", Map.of("text", textFormat));
        return new JSONObject()
                .put("systemInstruction", system)
                .put("contents", List.of(user))
                .put("generationConfig", config)
                .toString();
    }

    @Override
    public String answerText(LlmHttpReply reply) throws OpponentUnavailableException {
        JSONObject message = reply.readMessage();
        try {
            JSONObject candidate = message.getJSONArray("candidates").getJSONObject(0);
            if (!"STOP".equals(candidate.optString("finishReason"))) {
                throw new OpponentUnavailableException("Gemini did not return a complete " +
                        "decision.");
            }
            JSONArray parts = candidate.getJSONObject("content").getJSONArray("parts");
            StringBuilder answer = new StringBuilder();
            for (int index = 0; index < parts.length(); index++) {
                JSONObject part = parts.getJSONObject(index);
                if (!part.optBoolean("thought") && part.opt("text") instanceof String) {
                    answer.append(part.getString("text"));
                }
            }
            if (!answer.toString().isBlank()) {
                return answer.toString();
            }
        } catch (JSONException exception) {
            // The response may contain private input. Only emit our own message.
        }
        throw new OpponentUnavailableException("Gemini returned no readable decision.");
    }
}
