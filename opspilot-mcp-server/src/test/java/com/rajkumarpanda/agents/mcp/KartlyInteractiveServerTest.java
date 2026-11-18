package com.rajkumarpanda.agents.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ClientCapabilities;
import io.modelcontextprotocol.spec.McpSchema.CreateMessageRequest;
import io.modelcontextprotocol.spec.McpSchema.CreateMessageResult;
import io.modelcontextprotocol.spec.McpSchema.ElicitFormRequest;
import io.modelcontextprotocol.spec.McpSchema.ElicitResult;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;

/** The stateful profile: the server asks the client mid-call. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "opspilot.mcp.sessions.max=3")
@ActiveProfiles({"test", "interactive"})
@Import(PostgresTestContainer.class)
class KartlyInteractiveServerTest {

    @LocalServerPort
    int port;

    @Autowired
    McpSyncServer server;

    McpSyncClient client;

    /** What the fake "person" answers to elicitation; null declines. */
    final AtomicReference<String> chosenOrder = new AtomicReference<>();
    final AtomicReference<ElicitFormRequest> lastQuestion =
            new AtomicReference<>();
    final AtomicReference<CreateMessageRequest> lastSampling =
            new AtomicReference<>();
    final AtomicBoolean refuseSampling = new AtomicBoolean();
    final CompletableFuture<List<Tool>> toolsChanged =
            new CompletableFuture<>();

    @BeforeEach
    void connect() {
        client = McpClient.sync(TestKeys.transport(port, TestKeys.DESK))
                .capabilities(ClientCapabilities.builder()
                        .elicitation().sampling().build())
                .elicitation(request -> {
                    lastQuestion.set(request);
                    String order = chosenOrder.get();
                    return order == null
                            ? new ElicitResult(ElicitResult.Action.DECLINE,
                                    null, null)
                            : new ElicitResult(ElicitResult.Action.ACCEPT,
                                    Map.of("orderId", order), null);
                })
                .sampling(request -> {
                    lastSampling.set(request);
                    if (refuseSampling.get()) {
                        throw McpError.builder(-1)
                                .message("User rejected sampling request").build();
                    }
                    return CreateMessageResult.builder(Role.ASSISTANT,
                            "Asha Rao has two orders.", "test-model").build();
                })
                .toolsChangeConsumer(toolsChanged::complete)
                .build();
        client.initialize();
    }

    @AfterEach
    void disconnect() {
        client.closeGracefully();
    }

    static String text(CallToolResult result) {
        return ((TextContent) result.content().getFirst()).text();
    }

    CallToolResult call(String tool, Map<String, Object> arguments) {
        return client.callTool(
                CallToolRequest.builder(tool).arguments(arguments).build());
    }

    @Test
    void asksWhichOrderWhenTheCustomerHasSeveral() {
        chosenOrder.set("KRT-20931");

        CallToolResult result = call("findCustomerOrder",
                Map.of("customerId", 1));

        assertThat(lastQuestion.get().message()).contains("2 orders");
        assertThat(text(result)).contains("Cotton bedsheet set");
    }

    @Test
    void copesWhenThePersonDeclines() {
        chosenOrder.set(null);

        CallToolResult result = call("findCustomerOrder",
                Map.of("customerId", 1));

        assertThat(result.isError()).isFalse();
        assertThat(text(result)).contains("did not choose an order");
    }

    @Test
    void anAnswerOutsideTheChoicesIsNotTrusted() {
        chosenOrder.set("KRT-31107"); // another customer's order

        CallToolResult result = call("findCustomerOrder",
                Map.of("customerId", 1));

        assertThat(text(result)).contains("not one of the customer's");
    }

    @Test
    void usesTheClientsModelThroughSampling() {
        CallToolResult result = call("summarizeCustomer",
                Map.of("customerId", 1));

        assertThat(text(result)).isEqualTo("Asha Rao has two orders.");
        assertThat(lastSampling.get().maxTokens()).isEqualTo(200);
        assertThat(((TextContent) lastSampling.get().messages().getFirst()
                .content()).text()).contains("KRT-10482", "KRT-20931");
    }

    @Test
    void aRefusedSamplingIsAnAnswerNotACrash() {
        refuseSampling.set(true);

        CallToolResult result = call("summarizeCustomer",
                Map.of("customerId", 1));

        assertThat(result.isError()).isFalse();
        assertThat(text(result)).contains("did not allow its model");
    }

    @Test
    void limitsTheNumberOfSessions() {
        // max=3: this test's client holds one session.
        McpSyncClient second = McpClient.sync(
                TestKeys.transport(port, TestKeys.DESK)).build();
        McpSyncClient third = McpClient.sync(
                TestKeys.transport(port, TestKeys.DESK)).build();
        McpSyncClient fourth = McpClient.sync(
                TestKeys.transport(port, TestKeys.DESK)).build();
        try {
            second.initialize();
            third.initialize();
            assertThatThrownBy(fourth::initialize)
                    .hasStackTraceContaining("503");
        } finally {
            second.closeGracefully();
            third.closeGracefully();
            fourth.close();
        }
    }

    @Test
    @DirtiesContext
    void tellsClientsWhenTheToolListChanges() throws Exception {
        server.removeTool("pendingRefunds");

        List<Tool> tools = toolsChanged.get(10, TimeUnit.SECONDS);

        assertThat(tools).extracting(Tool::name)
                .contains("findOrder").doesNotContain("pendingRefunds");
    }
}
