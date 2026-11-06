package com.rajkumarpanda.agents.rawloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

class AgentLoopTest {

    static final String TOOL_USE = """
            {"content": [
               {"type": "text", "text": "Let me look that up."},
               {"type": "tool_use", "id": "toolu_01", "name": "findOrder",
                "input": {"orderId": "KRT-10482"}}],
             "stop_reason": "tool_use",
             "usage": {"input_tokens": 600, "output_tokens": 70}}
            """;

    static final String FINAL_ANSWER = """
            {"content": [
               {"type": "text", "text": "Your table lamp was delivered."}],
             "stop_reason": "end_turn",
             "usage": {"input_tokens": 700, "output_tokens": 20}}
            """;

    private final List<String> trace = new ArrayList<>();

    private AgentLoop agent(FakeMessagesServer server, int maxSteps) {
        ModelConfig config = server.config();
        return new AgentLoop(new MessagesClient(config), config,
                "You are a test assistant.", KartlyTools.all(), maxSteps,
                trace::add);
    }

    @Test
    void runsToolThenReturnsFinalAnswer() throws Exception {
        try (var server = new FakeMessagesServer()
                .reply(TOOL_USE).reply(FINAL_ANSWER)) {

            AgentLoop.Result result = agent(server, 5).run("Where is it?");

            assertThat(result.answer())
                    .isEqualTo("Your table lamp was delivered.");
            assertThat(result.steps()).isEqualTo(2);
            assertThat(result.stopReason()).isEqualTo("end_turn");
            assertThat(result.usage()).isEqualTo(new Usage(1300, 0, 90));

            // The second request carries the tool result for toolu_01.
            JsonNode toolResult = server.requests().get(1).body()
                    .path("messages").get(2).path("content").get(0);
            assertThat(toolResult.path("type").asString())
                    .isEqualTo("tool_result");
            assertThat(toolResult.path("tool_use_id").asString())
                    .isEqualTo("toolu_01");
            assertThat(toolResult.path("content").asString())
                    .contains("DELIVERED", "Table lamp");
        }
    }

    @Test
    void sendsHeadersAndToolDefinitions() throws Exception {
        try (var server = new FakeMessagesServer().reply(FINAL_ANSWER)) {
            agent(server, 5).run("Hello");

            var request = server.requests().get(0);
            assertThat(request.headers().get("X-api-key"))
                    .containsExactly("test-key");
            assertThat(request.headers().get("Anthropic-version"))
                    .containsExactly(MessagesClient.API_VERSION);
            assertThat(request.body().path("tools").get(0)
                    .path("name").asString()).isEqualTo("findOrder");
            assertThat(request.body().path("system").asString())
                    .isEqualTo("You are a test assistant.");
        }
    }

    @Test
    void stopsAfterMaxSteps() throws Exception {
        try (var server = new FakeMessagesServer().alwaysReply(TOOL_USE)) {
            assertThatThrownBy(() -> agent(server, 3).run("Loop forever"))
                    .isInstanceOf(AgentLoop.TooManyStepsException.class)
                    .hasMessageContaining("3 steps");
            assertThat(server.requests()).hasSize(3);
        }
    }

    @Test
    void unknownToolBecomesAnErrorResultNotACall() throws Exception {
        String unknownTool = TOOL_USE.replace("findOrder", "refundAll");
        try (var server = new FakeMessagesServer()
                .reply(unknownTool).reply(FINAL_ANSWER)) {

            agent(server, 5).run("Refund everything");

            JsonNode toolResult = server.requests().get(1).body()
                    .path("messages").get(2).path("content").get(0);
            assertThat(toolResult.path("is_error").asBoolean()).isTrue();
            assertThat(toolResult.path("content").asString())
                    .contains("Unknown tool: refundAll");
        }
    }
}
