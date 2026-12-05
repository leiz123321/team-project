package data_access.llm;

import org.json.JSONException;
import org.json.JSONObject;

import use_case.opponent_action.OpponentUnavailableException;

/**
 * What came back from one HTTP request: the status code and the body.
 */
public final class LlmHttpReply {
    private static final int OK = 200;
    private static final int FIRST_STATUS_AFTER_SUCCESS = 300;
    private static final int UNAUTHORIZED = 401;
    private static final int FORBIDDEN = 403;
    private static final int NOT_FOUND = 404;
    private static final int TOO_MANY_REQUESTS = 429;
    private static final int FIRST_SERVER_ERROR = 500;

    private final int statusCode;
    private final String body;

    /**
     * Creates a reply.
     *
     * @param statusCode the HTTP status code
     * @param body the text of the reply; null is taken as no text
     */
    LlmHttpReply(int statusCode, String body) {
        this.statusCode = statusCode;
        if (body == null) {
            this.body = "";
        } else {
            this.body = body;
        }
    }

    public int getStatusCode() {
        return this.statusCode;
    }

    /**
     * Returns the text of the reply, which is empty if there was none.
     */
    public String getBody() {
        return this.body;
    }

    /** Parses a successful reply, redacting server-provided text on errors. */
    public JSONObject readMessage() throws OpponentUnavailableException {
        int status = this.statusCode;
        if (status < OK || status >= FIRST_STATUS_AFTER_SUCCESS) {
            throw new OpponentUnavailableException(describeFailure(status));
        }
        try {
            return new JSONObject(this.body);
        } catch (JSONException exception) {
            throw new OpponentUnavailableException("The LLM service sent a reply that cannot be " +
                    "read.");
        }
    }

    /**
     * Describes an error status in words of this class only. Nothing from the
     * reply is quoted, so the description stays short and can never repeat
     * something that was sent.
     *
     * @param status the HTTP status code of the reply
     * @return a sentence that names the status and what it usually means
     */
    private static String describeFailure(int status) {
        String meaning;
        if (status == UNAUTHORIZED || status == FORBIDDEN) {
            meaning = "the API key was not accepted";
        } else if (status == NOT_FOUND) {
            meaning = "the model or the address was not found";
        } else if (status == TOO_MANY_REQUESTS) {
            meaning = "too many requests";
        } else if (status >= FIRST_SERVER_ERROR) {
            meaning = "the service has a problem";
        } else {
            meaning = "the request was not accepted";
        }
        return "The LLM service answered with HTTP " + status + ": " + meaning + ".";
    }
}
