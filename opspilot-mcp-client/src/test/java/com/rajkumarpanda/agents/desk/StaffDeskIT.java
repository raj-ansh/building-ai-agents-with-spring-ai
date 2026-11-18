package com.rajkumarpanda.agents.desk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The staff desk against the real kartly-orders server (interactive
 * profile, started from its jar) and a real model on Ollama.
 */
@SpringBootTest(properties = {"opspilot.desk.interactive=false",
        "spring.ai.model.chat=ollama"})
class StaffDeskIT {

    static final String SECRET = "it-desk-secret";
    static final int PORT = JarProcess.freePort();
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17")
                    .asCompatibleSubstituteFor("postgres"));
    static JarProcess server;

    @BeforeAll
    static void startServer() {
        assumeTrue(ollamaIsUp(), "Ollama not reachable; skipped");
        POSTGRES.start();
        server = JarProcess.start(
                "../opspilot-mcp-server/target/"
                        + "opspilot-mcp-server-1.0.0-SNAPSHOT.jar",
                Map.of("KARTLY_MCP_DESK_SECRET", SECRET),
                "--server.port=" + PORT,
                "--spring.profiles.active=interactive",
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword());
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.close();
        }
        POSTGRES.stop();
    }

    @DynamicPropertySource
    static void connection(DynamicPropertyRegistry registry) {
        registry.add("KARTLY_MCP_URL", () -> "http://localhost:" + PORT);
        registry.add("KARTLY_MCP_API_KEY", () -> "desk." + SECRET);
    }

    @TestConfiguration
    static class Person {
        @Bean
        @Primary
        ScriptedConsole scriptedConsole() {
            return new ScriptedConsole();
        }
    }

    @Autowired
    SyncMcpToolCallbackProvider mcpTools;

    @Autowired
    ScriptedConsole person;

    @Autowired
    DeskAgent agent;

    ToolCallback tool(String name) {
        return Arrays.stream(mcpTools.getToolCallbacks())
                .filter(t -> t.getToolDefinition().name().equals(name))
                .findFirst().orElseThrow();
    }

    @Test
    void onlyAllowedToolsReachTheModel() {
        assertThat(mcpTools.getToolCallbacks())
                .extracting(t -> t.getToolDefinition().name())
                .containsExactlyInAnyOrder("findOrder", "ordersOfCustomer",
                        "findCustomerOrder", "summarizeCustomer");
    }

    @Test
    void theServersQuestionGoesToThePerson() {
        person.answers("KRT-20931");

        String result = tool("findCustomerOrder").call("{\"customerId\":1}");

        assertThat(person.shown()).contains("[kartly-orders asks]",
                "choices: KRT-20931, KRT-10482"); // newest first
        assertThat(result).contains("Cotton bedsheet set");
    }

    @Test
    void samplingNeedsThePersonsApproval() {
        person.answers("n");

        String result = tool("summarizeCustomer").call("{\"customerId\":1}");

        // A refusal is a normal tool result the model can explain.
        assertThat(result).contains("did not allow its model");
        assertThat(person.shown())
                .contains("[kartly-orders wants to use your model]");
    }

    @Test
    void approvedSamplingUsesTheDesksModel() {
        person.answers("y", "y");

        String result = tool("summarizeCustomer").call("{\"customerId\":1}");

        assertThat(person.shown()).contains("[answer for kartly-orders]");
        assertThat(result).isNotBlank();
    }

    @Test
    void theAgentAnswersWithToolsFromTheServer() {
        person.answers();
        // Model answers vary; the plumbing gets three chances.
        AssertionError last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                assertThat(agent.ask(
                        "What did the customer buy in order KRT-10482?"))
                        .containsIgnoringCase("lamp");
                return;
            } catch (AssertionError e) {
                last = e;
                System.out.printf("Model attempt %d of 3 failed: %s%n",
                        attempt, e.getMessage().strip());
            }
        }
        throw last;
    }

    static boolean ollamaIsUp() {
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
