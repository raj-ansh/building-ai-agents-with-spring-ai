package com.rajkumarpanda.agents.desk;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

/**
 * OAuth 2.0 end to end: the development authorization server and the
 * kartly-orders server (oauth profile) from their jars, and the desk.
 * No model is called, so Ollama is not needed.
 */
@SpringBootTest(properties = {"opspilot.desk.interactive=false",
        "spring.ai.model.chat=ollama",
        "spring.ai.ollama.init.pull-model-strategy=never"})
@ActiveProfiles("oauth")
class StaffDeskOAuthIT {

    static final String CLIENT_SECRET = "it-client-secret";
    static final int AUTH_PORT = JarProcess.freePort();
    static final int MCP_PORT = JarProcess.freePort();
    static final String ISSUER = "http://localhost:" + AUTH_PORT;
    static final String MCP_URL = "http://localhost:" + MCP_PORT + "/mcp";
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17")
                    .asCompatibleSubstituteFor("postgres"));
    static JarProcess authServer;
    static JarProcess mcpServer;

    @BeforeAll
    static void startServers() {
        POSTGRES.start();
        authServer = JarProcess.start(
                "../opspilot-auth-server/target/"
                        + "opspilot-auth-server-1.0.0-SNAPSHOT.jar",
                Map.of("KARTLY_DESK_CLIENT_SECRET", CLIENT_SECRET,
                        "KARTLY_AUTH_ISSUER", ISSUER),
                "--server.port=" + AUTH_PORT);
        mcpServer = JarProcess.start(
                "../opspilot-mcp-server/target/"
                        + "opspilot-mcp-server-1.0.0-SNAPSHOT.jar",
                Map.of("KARTLY_AUTH_ISSUER", ISSUER),
                "--server.port=" + MCP_PORT,
                "--spring.profiles.active=oauth",
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword());
    }

    @AfterAll
    static void stopServers() {
        if (mcpServer != null) {
            mcpServer.close();
        }
        if (authServer != null) {
            authServer.close();
        }
        POSTGRES.stop();
    }

    @DynamicPropertySource
    static void connection(DynamicPropertyRegistry registry) {
        registry.add("KARTLY_MCP_URL", () -> "http://localhost:" + MCP_PORT);
        registry.add("KARTLY_AUTH_ISSUER", () -> ISSUER);
        registry.add("KARTLY_DESK_CLIENT_SECRET", () -> CLIENT_SECRET);
    }

    @Autowired
    List<McpSyncClient> clients;

    final HttpClient http = HttpClient.newHttpClient();

    HttpResponse<String> toolsList(String bearerToken) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(MCP_URL))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"jsonrpc":"2.0","id":1,"method":"tools/list"}
                        """));
        if (bearerToken != null) {
            request.header("Authorization", "Bearer " + bearerToken);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    String token(String resource) throws Exception {
        String basic = Base64.getEncoder().encodeToString(
                ("staff-desk:" + CLIENT_SECRET).getBytes(StandardCharsets.UTF_8));
        String form = "grant_type=client_credentials&scope=orders:read"
                + "&resource=" + URLEncoder.encode(resource, StandardCharsets.UTF_8);
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                        URI.create(ISSUER + "/oauth2/token"))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                HttpResponse.BodyHandlers.ofString());
        Matcher token = Pattern.compile("\"access_token\":\"([^\"]+)\"")
                .matcher(response.body());
        assertThat(token.find()).as(response.body()).isTrue();
        return token.group(1);
    }

    @Test
    void theDeskCallsToolsWithItsOwnToken() {
        CallToolResult result = clients.getFirst().callTool(
                CallToolRequest.builder("findOrder")
                        .arguments(Map.of("orderId", "KRT-10482")).build());

        assertThat(result.isError()).isFalse();
        assertThat(((TextContent) result.content().getFirst()).text())
                .contains("Table lamp");
    }

    @Test
    void withoutATokenTheServerSaysWhereToGetOne() throws Exception {
        HttpResponse<String> response = toolsList(null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("WWW-Authenticate"))
                .hasValueSatisfying(h -> assertThat(h).contains(
                        "resource_metadata=http://localhost:" + MCP_PORT
                                + "/.well-known/oauth-protected-resource/mcp"));

        HttpResponse<String> metadata = http.send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + MCP_PORT
                                + "/.well-known/oauth-protected-resource/mcp"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(metadata.body()).contains(ISSUER);
    }

    @Test
    void aTokenForThisServerIsAccepted() throws Exception {
        assertThat(toolsList(token(MCP_URL)).statusCode()).isEqualTo(200);
    }

    @Test
    void aTokenForAnotherServerIsRejected() throws Exception {
        String elsewhere = "http://localhost:" + MCP_PORT + "/other";

        assertThat(toolsList(token(elsewhere)).statusCode()).isEqualTo(401);
    }
}
