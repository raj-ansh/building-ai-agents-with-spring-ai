package com.rajkumarpanda.agents.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

/** Who may call the server, and which tools each key may use. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgresTestContainer.class)
class KartlyApiKeyTest {

    @LocalServerPort
    int port;

    int post(String apiKey) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/mcp"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"jsonrpc":"2.0","id":1,"method":"tools/list"}
                        """));
        if (apiKey != null) {
            request.header("X-API-Key", apiKey);
        }
        return HttpClient.newHttpClient().send(request.build(),
                HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    CallToolResult pendingRefunds(String apiKey) {
        McpSyncClient client = McpClient.sync(
                TestKeys.transport(port, apiKey)).build();
        try {
            client.initialize();
            return client.callTool(
                    CallToolRequest.builder("pendingRefunds")
                            .arguments(Map.of()).build());
        } finally {
            client.closeGracefully();
        }
    }

    @Test
    void aRequestWithoutAKeyIsRejected() throws Exception {
        assertThat(post(null)).isEqualTo(401);
    }

    @Test
    void aWrongSecretIsRejected() throws Exception {
        assertThat(post("desk.not-the-secret")).isEqualTo(401);
        assertThat(post("nobody.test-desk-secret")).isEqualTo(401);
    }

    @Test
    void aValidKeyIsAccepted() throws Exception {
        assertThat(post(TestKeys.DESK)).isEqualTo(200);
    }

    @Test
    void theDeskKeyMayNotReadRefunds() {
        CallToolResult result = pendingRefunds(TestKeys.DESK);

        assertThat(result.isError()).isTrue();
        assertThat(((TextContent) result.content().getFirst()).text())
                .containsIgnoringCase("denied");
    }

    @Test
    void theRefundKeyMay() {
        CallToolResult result = pendingRefunds(TestKeys.REFUNDS);

        assertThat(result.isError()).isFalse();
    }
}
