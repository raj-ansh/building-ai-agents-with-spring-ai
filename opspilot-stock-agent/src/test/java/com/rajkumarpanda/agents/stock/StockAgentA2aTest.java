package com.rajkumarpanda.agents.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.a2aproject.sdk.A2A;
import org.a2aproject.sdk.client.Client;
import org.a2aproject.sdk.client.TaskEvent;
import org.a2aproject.sdk.client.config.ClientConfig;
import org.a2aproject.sdk.client.transport.jsonrpc.JSONRPCTransport;
import org.a2aproject.sdk.client.transport.jsonrpc.JSONRPCTransportConfig;
import org.a2aproject.sdk.client.transport.spi.interceptors.ClientCallContext;
import org.a2aproject.sdk.spec.AgentCard;
import org.a2aproject.sdk.spec.Task;
import org.a2aproject.sdk.spec.TextPart;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The stock agent over real HTTP with the A2A Java client, and a scripted
 * model: discovery, the API key check, and one answer from the tool.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = { "spring.ai.model.chat=none",
                "opspilot.stock.caller-keys.support=test-key" })
class StockAgentA2aTest {

    /** Calls checkStock first, then answers with what the tool returned. */
    static class ScriptedModel implements ChatModel {
        @Override
        public ChatResponse call(Prompt prompt) {
            List<Message> messages = prompt.getInstructions();
            Message last = messages.get(messages.size() - 1);
            AssistantMessage answer = last instanceof ToolResponseMessage tool
                    ? new AssistantMessage("From the warehouse: "
                            + tool.getResponses().getFirst().responseData())
                    : AssistantMessage.builder().content("")
                            .toolCalls(List.of(new AssistantMessage.ToolCall(
                                    "call_1", "function", "checkStock",
                                    "{\"product\":\"Table lamp\"}")))
                            .build();
            return new ChatResponse(List.of(new Generation(answer)));
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder().build();
        }
    }

    @TestConfiguration
    static class Scripted {
        @Bean
        @Primary
        ChatModel scriptedModel() {
            return new ScriptedModel();
        }
    }

    /** A free port, known before the Agent Card is built. */
    static final int PORT = freePort();

    @DynamicPropertySource
    static void port(DynamicPropertyRegistry registry) {
        registry.add("server.port", () -> PORT);
    }

    String baseUrl = "http://localhost:" + PORT;

    static int freePort() {
        try (java.net.ServerSocket socket = new java.net.ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    @Test
    void theAgentCardIsPublic() throws Exception {
        AgentCard card = A2A.getAgentCard(baseUrl);

        assertThat(card.name()).isEqualTo("Kartly stock agent");
        assertThat(card.skills()).extracting("id").containsExactly(
                "stock-level");
    }

    @Test
    void aCallWithoutTheKeyIsRefused() throws Exception {
        assertThatThrownBy(() -> ask("Is the table lamp in stock?", null))
                .hasMessageContaining("Authentication failed");
    }

    @Test
    void aCallWithTheKeyIsAnsweredByTheTool() throws Exception {
        String answer = ask("Is the table lamp in stock?", "test-key");

        assertThat(answer).contains("Table lamp", "2026-12-04");
    }

    /** One message, one completed task, its text artifact. */
    String ask(String question, String key) throws Exception {
        CompletableFuture<Task> done = new CompletableFuture<>();
        Client client = Client.builder(A2A.getAgentCard(baseUrl))
                .clientConfig(ClientConfig.builder()
                        .setStreaming(false).build())
                .withTransport(JSONRPCTransport.class,
                        new JSONRPCTransportConfig())
                .addConsumer((event, card) -> {
                    if (event instanceof TaskEvent taskEvent) {
                        done.complete(taskEvent.getTask());
                    }
                })
                .build();
        try (client) {
            client.sendMessage(A2A.toUserMessage(question),
                    key == null ? null : new ClientCallContext(Map.of(),
                            Map.of(CallerKeys.HEADER, key)));
            Task task = done.get(30, TimeUnit.SECONDS);
            return task.artifacts().stream()
                    .flatMap(artifact -> artifact.parts().stream())
                    .filter(TextPart.class::isInstance)
                    .map(part -> ((TextPart) part).text())
                    .reduce("", String::concat);
        }
    }
}
