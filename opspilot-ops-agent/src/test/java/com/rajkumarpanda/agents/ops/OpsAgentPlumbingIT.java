package com.rajkumarpanda.agents.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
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
import org.springframework.context.annotation.Primary;

import tools.jackson.databind.json.JsonMapper;

/**
 * The agent's real tools, workspace and Docker sandbox, driven by a
 * scripted model instead of a real one: Skill, then Bash, then Write
 * with what Bash printed. Proves the plumbing, not a model's judgement.
 */
@SpringBootTest(properties = "spring.ai.model.chat=none")
class OpsAgentPlumbingIT {

    @BeforeAll
    static void dockerMustBeRunning() throws Exception {
        Process docker = new ProcessBuilder("docker", "version").start();
        assumeTrue(docker.waitFor(30, TimeUnit.SECONDS)
                && docker.exitValue() == 0, "Docker not available; skipped");
    }

    /** Asks for the skill, runs its script, writes the script's output. */
    static class ScriptedModel implements ChatModel {
        private static final JsonMapper JSON = JsonMapper.builder().build();
        private final AtomicInteger step = new AtomicInteger();

        @Override
        public ChatResponse call(Prompt prompt) {
            AssistantMessage answer = switch (step.incrementAndGet()) {
                case 1 -> toolCall("Skill", "{\"command\":\"refund-report\"}");
                case 2 -> toolCall("Bash", "{\"command\":\"sh skills/"
                        + "refund-report/totals.sh exports/refunds.csv\"}");
                case 3 -> toolCall("Write", JSON.writeValueAsString(
                        java.util.Map.of("filePath",
                                "/workspace/reports/refund-report.md",
                                "content", "# Refund report\n\n"
                                        + lastToolResult(prompt))));
                default -> new AssistantMessage("Wrote "
                        + "/workspace/reports/refund-report.md.");
            };
            return new ChatResponse(List.of(new Generation(answer)),
                    ChatResponseMetadata.builder().model("scripted")
                            .usage(new DefaultUsage(100, 10)).build());
        }

        static AssistantMessage toolCall(String name, String arguments) {
            return AssistantMessage.builder().content("")
                    .toolCalls(List.of(new AssistantMessage.ToolCall(
                            "call_" + name, "function", name, arguments)))
                    .build();
        }

        static String lastToolResult(Prompt prompt) {
            List<Message> messages = prompt.getInstructions();
            ToolResponseMessage last = (ToolResponseMessage) messages
                    .get(messages.size() - 1);
            return JSON.readValue(last.getResponses().getFirst()
                    .responseData(), String.class);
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

    @Autowired
    OpsAgent agent;

    @Test
    void skillThenSandboxThenFileEndToEnd() throws Exception {
        OpsAgent.Result result = agent.run("Make the refund report.");

        assertThat(result.toolCalls()).extracting(AuditLog.Entry::tool)
                .containsExactly("Skill", "Bash", "Write");
        // The skill's base directory is shown as /workspace, not the host.
        assertThat(result.toolCalls().get(0).result()).contains(
                "/workspace/skills/refund-report")
                .doesNotContain(result.workspace().root().toString());
        assertThat(result.toolCalls().get(1).result())
                .contains("damaged,3,122.60", "late,2,125.40");
        assertThat(Files.readString(result.workspace().root()
                .resolve("reports/refund-report.md")))
                .contains("# Refund report", "damaged,3,122.60");
        assertThat(result.answer()).contains("refund-report.md");
        assertThat(result.limitReached()).isFalse();
    }
}
