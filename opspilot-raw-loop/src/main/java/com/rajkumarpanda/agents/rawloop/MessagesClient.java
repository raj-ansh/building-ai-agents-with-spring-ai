package com.rajkumarpanda.agents.rawloop;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Sends one request to POST /v1/messages and returns the JSON reply. */
public class MessagesClient {

    static final String API_VERSION = "2026-10-21";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final JsonMapper json = JsonMapper.builder().build();
    private final ModelConfig config;
    private final boolean logJson =
            "true".equals(System.getenv("OPSPILOT_LOG_JSON"));

    public MessagesClient(ModelConfig config) {
        this.config = config;
    }

    public JsonNode send(JsonNode requestBody) {
        String body = json.writeValueAsString(requestBody);
        log("request", body);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(config.baseUrl() + "/v1/messages"))
                .timeout(config.timeout())
                .header("content-type", "application/json")
                .header("x-api-key", config.apiKey())
                .header("anthropic-version", API_VERSION)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> response = sendOrFail(request);
        log("response", response.body());
        if (response.statusCode() != 200) {
            throw new ModelApiException(
                    response.statusCode(), response.body());
        }
        return json.readTree(response.body());
    }

    private void log(String label, String body) {
        if (logJson) {
            System.out.println("--- " + label + " ---");
            System.out.println(body);
        }
    }

    private HttpResponse<String> sendOrFail(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (java.io.IOException e) {
            throw new ModelApiException(0, e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ModelApiException(0, "interrupted");
        }
    }

    /** The model API answered with an error, or could not be reached. */
    public static class ModelApiException extends RuntimeException {
        private final int status;

        public ModelApiException(int status, String body) {
            super("Model API error " + status + ": " + body);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }
}
