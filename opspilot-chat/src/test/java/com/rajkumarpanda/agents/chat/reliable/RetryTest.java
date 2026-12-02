package com.rajkumarpanda.agents.chat.reliable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.RetryUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.backoff.BackOffExecution;
import org.springframework.web.client.ResourceAccessException;

import com.rajkumarpanda.agents.chat.PostgresTestContainer;
import com.rajkumarpanda.agents.chat.reliable.FakeOllama.Step;

/** The real Ollama chat model against a fake Ollama on localhost. */
@SpringBootTest(properties = { "spring.ai.model.chat=ollama",
        "spring.ai.model.embedding=none",
        "spring.ai.ollama.init.pull-model-strategy=never",
        "spring.http.clients.read-timeout=1s",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@Import(PostgresTestContainer.class)
class RetryTest {

    static final FakeOllama ollama = new FakeOllama();

    @DynamicPropertySource
    static void fakeOllama(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.ollama.base-url", ollama::url);
    }

    @AfterAll
    static void stop() {
        ollama.close();
    }

    @MockitoBean
    EmbeddingModel embeddings;

    @Autowired
    ChatModel model;

    String ask() {
        return model.call(new Prompt("Hi")).getResult().getOutput()
                .getText();
    }

    @Test
    void springAisDefaultWaitsUpTo22Minutes() {
        assertThat(totalWait(RetryUtils.DEFAULT_RETRY_TEMPLATE
                .getRetryPolicy())).isEqualTo(Duration.ofSeconds(1322));
    }

    @Test
    void aServerErrorIsRetriedTwice() {
        ollama.script(new Step(503, 0), new Step(503, 0), new Step(200, 0));

        assertThat(ask()).isEqualTo("Hi.");
        assertThat(ollama.requests).hasValue(3);
    }

    @Test
    void tooManyRequestsIsRetried() {
        ollama.script(new Step(429, 0), new Step(200, 0));

        assertThat(ask()).isEqualTo("Hi.");
        assertThat(ollama.requests).hasValue(2);
    }

    @Test
    void aBadRequestIsNotRetried() {
        ollama.script(new Step(400, 0));

        assertThatThrownBy(this::ask)
                .isInstanceOf(NonTransientAiException.class);
        assertThat(ollama.requests).hasValue(1);
    }

    @Test
    void aSlowAnswerTimesOutAndIsNotRetried() {
        ollama.script(new Step(200, 3000));
        long start = System.nanoTime();

        assertThatThrownBy(this::ask)
                .isInstanceOf(ResourceAccessException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start))
                .isLessThan(Duration.ofMillis(2500));
        assertThat(ollama.requests).hasValue(1);
    }

    @Test
    void allWaitsStopAtTheRetryWindow() {
        // Ten failures: without the 10 s window this would take minutes.
        ollama.script(Stream.generate(() -> new Step(503, 0)).limit(10)
                .toArray(Step[]::new));
        long start = System.nanoTime();

        assertThatThrownBy(this::ask).isNotNull();
        assertThat(Duration.ofNanos(System.nanoTime() - start))
                .isLessThan(Duration.ofSeconds(11));
    }

    /** All the waits between attempts, if every attempt fails at once. */
    static Duration totalWait(RetryPolicy policy) {
        BackOffExecution waits = policy.getBackOff().start();
        long total = 0;
        for (long wait = waits.nextBackOff();
                wait != BackOffExecution.STOP; wait = waits.nextBackOff()) {
            total += wait;
        }
        return Duration.ofMillis(total);
    }
}
