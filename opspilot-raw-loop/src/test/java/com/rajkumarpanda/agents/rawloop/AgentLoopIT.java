package com.rajkumarpanda.agents.rawloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Runs the loop against a real model: Ollama by default, or Claude when
 * OPSPILOT_PROVIDER=anthropic. Skipped when the model is not reachable.
 */
class AgentLoopIT {

    @Test
    void answersFromTheToolResult() {
        ModelConfig config = ModelConfig.fromEnv();
        assumeTrue(reachable(config), "model API not reachable; skipped");

        List<String> trace = new ArrayList<>();
        AgentLoop agent = new AgentLoop(new MessagesClient(config), config,
                RawLoopApp.SYSTEM_PROMPT, KartlyTools.all(), 5, trace::add);

        AgentLoop.Result result =
                agent.run("What did I buy in order KRT-10482?");

        // Models word answers differently; check behaviour, not wording.
        assertThat(trace).anyMatch(line -> line.contains("findOrder"));
        assertThat(result.answer().toLowerCase()).contains("lamp");
        assertThat(result.usage().inputTokens()).isPositive();
    }

    private static boolean reachable(ModelConfig config) {
        if ("anthropic".equals(config.provider())) {
            return true; // fromEnv() already required the API key
        }
        try {
            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(
                            URI.create(config.baseUrl() + "/api/tags"))
                            .timeout(Duration.ofSeconds(3)).build(),
                    HttpResponse.BodyHandlers.ofString());
            return response.body().contains(config.model());
        } catch (Exception e) {
            return false;
        }
    }
}
