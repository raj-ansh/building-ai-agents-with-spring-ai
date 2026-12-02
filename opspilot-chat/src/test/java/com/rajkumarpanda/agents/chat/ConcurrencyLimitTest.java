package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.resilience.InvocationRejectedException;

import com.rajkumarpanda.agents.memory.ConversationIds;

/** @ConcurrencyLimit on the agent: one turn at a time in this test. */
@SpringBootTest(properties = { "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none",
        "opspilot.reliability.max-concurrent-turns=1",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@Import({ PostgresTestContainer.class, ConcurrencyLimitTest.Model.class })
class ConcurrencyLimitTest {

    /** A model that answers only when the test lets it. */
    static class GatedChatModel implements ChatModel {

        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);

        @Override
        public ChatResponse call(Prompt prompt) {
            entered.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return new ChatResponse(
                    List.of(new Generation(new AssistantMessage("Done."))),
                    ChatResponseMetadata.builder()
                            .usage(new DefaultUsage(10, 2)).build());
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder().build();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Model {
        @Bean
        GatedChatModel chatModel() {
            return new GatedChatModel();
        }

        @Bean
        WordHashEmbeddingModel embeddingModel() {
            return new WordHashEmbeddingModel();
        }
    }

    @Autowired
    ConversationService conversations;

    @Autowired
    GatedChatModel model;

    @Test
    void aSecondTurnAtTheSameTimeIsRejected() throws Exception {
        CompletableFuture<AgentResponse> first = CompletableFuture
                .supplyAsync(() -> conversations.send(1L,
                        ConversationIds.newConversation(), "Hi"));
        assertThat(model.entered.await(10, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(() -> conversations.send(2L,
                        ConversationIds.newConversation(), "Hi"))
                .isInstanceOf(InvocationRejectedException.class);

        model.release.countDown();
        assertThat(first.get(10, TimeUnit.SECONDS).answer())
                .isEqualTo("Done.");
    }
}
