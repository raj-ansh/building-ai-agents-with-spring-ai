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

    @Autowired
    TriageService triageService;

    @Test
    void triagesAMessageIntoARecord() {
        TicketTriage triage = triageService.triage(
                "Order KRT-31107 still hasn't arrived. Where is my parcel?");

        // Only the shape is certain. On llama3.2:3b the intent was
        // DELIVERY in 3 of 7 runs; Chapter 18 measures judgement properly.
        assertThat(triage.orderId()).isEqualTo("KRT-31107");
        assertThat(triage.intent()).isNotNull();
        assertThat(triage.urgency()).isNotNull();
        assertThat(triage.summary()).isNotBlank();
    }

    @Test
    void streamsAnAnswer() {
        var pieces = askService.stream(new AskRequest(
                "What did I buy?", "KRT-10482", false))
                .collectList().block();

        assertThat(pieces).isNotEmpty();
        assertThat(String.join("", pieces).toLowerCase()).contains("lamp");
    }

    @Test
    void classifiesClearMessages() {
        ModelAttempts.upToThreeTimes(() -> {
            assertThat(intentClassifier.classify(
                    "The vase was broken when it arrived. I want a refund."))
                    .isEqualTo(IntentClassifier.Intent.REFUND);
            assertThat(intentClassifier.classify(
                    "My order was supposed to arrive yesterday. Where is it?"))
                    .isEqualTo(IntentClassifier.Intent.DELIVERY);
        });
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
