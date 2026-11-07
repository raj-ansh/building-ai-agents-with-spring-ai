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

/**
 * The real thing: Spring AI + local Ollama + PostgreSQL in a container.
 * Skipped when Ollama is not running on localhost:11434.
 */
@SpringBootTest(properties = "spring.ai.model.chat=ollama")
@Import(PostgresTestContainer.class)
class AskIT {

    @BeforeAll
    static void ollamaMustBeRunning() {
        assumeTrue(ollamaIsUp(), "Ollama not reachable; skipped");
    }

    @Autowired
    AskService askService;

    @Autowired
    IntentClassifier intentClassifier;

    @Test
    void classifiesClearMessages() {
        assertThat(intentClassifier.classify(
                "The vase was broken when it arrived. I want a refund."))
                .isEqualTo(IntentClassifier.Intent.REFUND);
        assertThat(intentClassifier.classify(
                "My order was supposed to arrive yesterday. Where is it?"))
                .isEqualTo(IntentClassifier.Intent.DELIVERY);
    }

    @Test
    void answersFromTheOrderFacts() {
        AskResponse response = askService.ask(new AskRequest(
                "What did I buy, and has it arrived?", "KRT-10482", false));

        assertThat(response.answer().toLowerCase()).contains("lamp");
        assertThat(response.model()).startsWith("llama3.2");
        assertThat(response.inputTokens()).isPositive();
    }

    private static boolean ollamaIsUp() {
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
