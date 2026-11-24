package com.rajkumarpanda.agents.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

/**
 * STDIO mode, the way a desktop client runs it: the client starts the
 * packaged jar as a child process. Runs after "mvn package".
 */
class KartlyMcpStdioIT {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17")
                    .asCompatibleSubstituteFor("postgres"));

    @BeforeAll
    static void startDatabase() {
        POSTGRES.start();
    }

    @AfterAll
    static void stopDatabase() {
        POSTGRES.stop();
    }

    @Test
    void aChildProcessServesToolsOverStdio() {
        String java = Path.of(System.getProperty("java.home"), "bin", "java")
                .toString();
        ServerParameters server = ServerParameters.builder(java)
                .args("-jar", "target/opspilot-mcp-server-1.0.0-SNAPSHOT.jar",
                        "--spring.profiles.active=stdio",
                        "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                        "--spring.datasource.username="
                                + POSTGRES.getUsername(),
                        "--spring.datasource.password="
                                + POSTGRES.getPassword())
                .build();
        // A Spring Boot server needs some seconds to start: wait for it.
        // The initialize request is bounded by requestTimeout too, so
        // both must allow for a slow start (it took 30 s on a busy PC).
        McpSyncClient client = McpClient.sync(new StdioClientTransport(
                server, McpJsonDefaults.getMapper()))
                .initializationTimeout(Duration.ofSeconds(120))
                .requestTimeout(Duration.ofSeconds(120))
                .build();
        try {
            // Any stray log line on stdout would break this handshake.
            client.initialize();
            CallToolResult result = client.callTool(
                    CallToolRequest.builder("findOrder")
                            .arguments(Map.of("orderId", "KRT-10482")).build());

            assertThat(((TextContent) result.content().getFirst()).text())
                    .contains("Table lamp");
        } finally {
            client.closeGracefully();
        }
    }
}
