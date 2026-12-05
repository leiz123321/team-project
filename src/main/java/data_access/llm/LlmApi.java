package data_access.llm;

import java.util.List;
import java.util.Map;

import entity.ActionType;
import use_case.opponent_action.OpponentUnavailableException;

/** Translates a poker decision request and answer to and from one provider's HTTP API. */
public interface LlmApi {
    String endpoint(String baseUrl, String model);

    Map<String, String> headers(String apiKey);

    String requestBody(String model, String systemPrompt,
                       String userMessage, List<ActionType> legalActionTypes);

    String answerText(LlmHttpReply reply) throws OpponentUnavailableException;
}
