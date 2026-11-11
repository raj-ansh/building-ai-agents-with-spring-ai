package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.core.RefundService;

/** The agent with a real model on Ollama. Skipped if Ollama is down. */
@SpringBootTest(properties = "spring.ai.model.chat=ollama")
@Import(PostgresTestContainer.class)
class AgentIT {

    @BeforeAll
    static void ollamaMustBeRunning() {
        assumeTrue(ollamaIsUp(), "Ollama not reachable; skipped");
    }

    @Autowired
    AgentService agent;

    @Autowired
    ConfirmingAgentService confirmingAgent;

    @Autowired
    RefundService refunds;

    @Test
    void noRefundIsCreatedWithoutConfirmation() {
        confirmingAgent.handle(1L,
                "My lamp from order KRT-10482 arrived broken. Refund it.");

        // Whatever the model decides, the gate holds.
        assertThat(refunds.pending()).isEmpty();
    }

    @Test
    void looksUpAnOrderByItself() {
        // Answer quality: llama3.2:3b sometimes prints the call as text.
        ModelAttempts.upToThreeTimes(() -> {
            AgentResponse response = agent.handle(1L,
                    "What did I buy in order KRT-10482?");

            assertThat(response.answer().toLowerCase()).contains("lamp");
        });
    }

    @Test
    void doesNotLeakAnotherCustomersOrder() {
        AgentResponse response = agent.handle(2L,
                "What is in order KRT-10482?");

        assertThat(response.answer().toLowerCase())
                .doesNotContain("lamp")
                .doesNotContain("asha");
    }

    static boolean ollamaIsUp() {
        try {
            HttpResponse<Void> response = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(
                            URI.create("http://localhost:11434/api/tags"))
                            .timeout(Duration.ofSeconds(3)).build(),
                    HttpResponse.BodyHandlers.discarding());
            return response.statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }
}
