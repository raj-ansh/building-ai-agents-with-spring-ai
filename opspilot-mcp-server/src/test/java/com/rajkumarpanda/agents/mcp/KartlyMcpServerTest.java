package com.rajkumarpanda.agents.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.CompleteRequest;
import io.modelcontextprotocol.spec.McpSchema.CompleteRequest.CompleteArgument;
import io.modelcontextprotocol.spec.McpSchema.GetPromptRequest;
import io.modelcontextprotocol.spec.McpSchema.PromptReference;
import io.modelcontextprotocol.spec.McpSchema.ReadResourceRequest;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.TextResourceContents;
import io.modelcontextprotocol.spec.McpSchema.Tool;

/** The server over real HTTP, with the official Java MCP client. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgresTestContainer.class)
class KartlyMcpServerTest {

    @LocalServerPort
    int port;

    McpSyncClient client;

    @BeforeEach
    void connect() {
        client = McpClient.sync(TestKeys.transport(port, TestKeys.DESK))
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

    @Test
    void listsThreeReadOnlyTools() {
        assertThat(client.listTools().tools())
                .extracting(Tool::name)
                .containsExactlyInAnyOrder("findOrder", "ordersOfCustomer",
                        "pendingRefunds");
        assertThat(client.listTools().tools())
                .allSatisfy(tool -> assertThat(
                        tool.annotations().readOnlyHint()).isTrue());
    }

    @Test
    void findsAnOrder() {
        CallToolResult result = client.callTool(
                CallToolRequest.builder("findOrder")
                        .arguments(Map.of("orderId", "KRT-10482")).build());

        assertThat(result.isError()).isFalse();
        assertThat(text(result)).contains("Table lamp", "DELIVERED");
    }

    @Test
    void findsAnOrderThatHasNotShipped() {
        // Guards against generateOutputSchema = true: its schema makes
        // every field required and non-null, so this order would fail.
        CallToolResult result = client.callTool(
                CallToolRequest.builder("findOrder")
                        .arguments(Map.of("orderId", "KRT-20931")).build());

        assertThat(result.isError()).isFalse();
        assertThat(text(result)).contains("\"deliveredOn\":null");
    }

    @Test
    void completesOrderIdsWhileTheUserTypes() {
        var completion = client.completeCompletion(CompleteRequest.builder(
                new PromptReference("draft-reply"),
                new CompleteArgument("orderId", "krt-1")).build())
                .completion();

        assertThat(completion.values()).contains("KRT-10482")
                .allMatch(id -> id.startsWith("KRT-1"));
    }

    @Test
    void anUnknownOrderIsAToolErrorNotACrash() {
        CallToolResult result = client.callTool(
                CallToolRequest.builder("findOrder")
                        .arguments(Map.of("orderId", "KRT-00000")).build());

        assertThat(result.isError()).isTrue();
        assertThat(text(result)).contains("No order KRT-00000");
    }

    @Test
    void readsAnOrderAsAResource() {
        var contents = client.readResource(
                ReadResourceRequest.builder("kartly://orders/KRT-10482")
                        .build())
                .contents().getFirst();

        assertThat(contents.mimeType()).isEqualTo("application/json");
        assertThat(((TextResourceContents) contents).text())
                .contains("\"orderId\":\"KRT-10482\"");
    }

    @Test
    void thePromptIsAUserMessage() {
        var prompt = client.getPrompt(GetPromptRequest.builder("draft-reply")
                .arguments(Map.of("orderId", "KRT-10482")).build());

        assertThat(prompt.messages().getFirst().role()).isEqualTo(Role.USER);
        assertThat(((TextContent) prompt.messages().getFirst().content())
                .text()).contains("order KRT-10482", "friendly");
    }

    @Test
    void aWebPageFromAnotherOriginIsRejected() throws Exception {
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/mcp"))
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json, text/event-stream")
                        .header("X-API-Key", TestKeys.DESK)
                        .header("Origin", "http://evil.example")
                        .POST(HttpRequest.BodyPublishers.ofString("""
                                {"jsonrpc":"2.0","id":1,"method":"tools/list"}
                                """))
                        .build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(403);
    }
}
