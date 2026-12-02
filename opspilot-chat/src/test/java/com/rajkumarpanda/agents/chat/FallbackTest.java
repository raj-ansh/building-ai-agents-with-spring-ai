package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.anthropic.errors.BadRequestException;
import com.rajkumarpanda.agents.chat.observe.FakeClaude;
import com.rajkumarpanda.agents.memory.ConversationIds;

import io.micrometer.core.instrument.MeterRegistry;

/** Claude (a fake one) first; the scripted local model when it fails. */
@SpringBootTest(properties = { "spring.ai.model.chat=anthropic",
        "spring.ai.model.embedding=none",
        "spring.ai.anthropic.api-key=not-a-real-key",
        "opspilot.fallback.enabled=true",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@Import(PostgresTestContainer.class)
class FallbackTest {

    static final FakeClaude claude = new FakeClaude();

    static final ScriptedChatModel local = new ScriptedChatModel();

    @DynamicPropertySource
    static void fakeClaude(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.anthropic.base-url", claude::url);
    }

    @AfterAll
    static void stop() {
        claude.close();
    }

    @TestBean(name = "fallbackModel")
    ChatModel fallbackModel;

    static ChatModel fallbackModel() {
        return local;
    }

    @MockitoBean
    EmbeddingModel embeddings;

    @Autowired
    AgentService agent;

    @Autowired
    ConversationService conversations;

    @Autowired
    MeterRegistry meters;

    @BeforeEach
    void clean() {
        claude.reset();
        meters.clear();
    }

    @Test
    void anOverloadedClaudeFallsBackForEachModelCall() {
        claude.fail(529, 6);
        local.script(toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("Your lamp was delivered."));

        AgentResponse response = agent.handle(1L, "Where is my lamp?");

        assertThat(response.answer()).isEqualTo("Your lamp was delivered.");
        // Two model calls; each tried Claude three times (two retries).
        assertThat(claude.requests).hasSize(6);
        assertThat(meters.counter("opspilot.ai.fallbacks",
                "error", "InternalServerException").count()).isEqualTo(2);
    }

    @Test
    void theFallbackGetsItsOwnOptionsWithTheRequestsTools() {
        claude.fail(529, 3);
        local.script(text("Hello."));

        agent.handle(1L, "Hi");

        var options = local.prompts.getFirst().getOptions();
        assertThat(options).isNotInstanceOf(AnthropicChatOptions.class);
        assertThat(options.getModel()).isNull();
        assertThat(((ToolCallingChatOptions) options).getToolCallbacks())
                .extracting(t -> t.getToolDefinition().name())
                .contains("findOrder", "requestRefund");
        assertThat(((ToolCallingChatOptions) options).getToolContext())
                .containsEntry("customerId", 1L);
    }

    @Test
    void aBadRequestIsNotSentTwice() {
        claude.fail(400, 1);
        local.script(text("Hello."));

        assertThatThrownBy(() -> agent.handle(1L, "Hi"))
                .isInstanceOf(BadRequestException.class);
        assertThat(claude.requests).hasSize(1);
        assertThat(local.prompts).isEmpty();
    }

    @Test
    void claudesSdkWaitsAsLongAsRetryAfterSays() {
        claude.fail(429, 3, "retry-after", "2");
        local.script(text("Hello."));
        long start = System.nanoTime();

        agent.handle(1L, "Hi");

        assertThat(Duration.ofNanos(System.nanoTime() - start))
                .isGreaterThanOrEqualTo(Duration.ofSeconds(4));
        assertThat(local.prompts).hasSize(1);
    }

    @Test
    void aStreamFallsBackBeforeItsFirstWord() {
        claude.fail(500, 3);
        local.script(text("Hello."));

        String answer = conversations.stream(1L,
                        ConversationIds.newConversation(), "Hi", tool -> { })
                .toStream()
                .map(r -> r.getResult().getOutput().getText())
                .collect(Collectors.joining());

        assertThat(answer).isEqualTo("Hello.");
    }
}
