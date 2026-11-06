package com.rajkumarpanda.agents.rawloop;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** The agent loop from Chapter 1, written by hand. */
public class AgentLoop {

    public record Result(String answer, String stopReason, int steps,
            Usage usage) {
    }

    private final MessagesClient client;
    private final ModelConfig config;
    private final String systemPrompt;
    private final Map<String, Tool> tools;
    private final int maxSteps;
    private final Consumer<String> trace;
    private final JsonMapper json = JsonMapper.builder().build();

    public AgentLoop(MessagesClient client, ModelConfig config,
            String systemPrompt, List<Tool> tools, int maxSteps,
            Consumer<String> trace) {
        this.client = client;
        this.config = config;
        this.systemPrompt = systemPrompt;
        // Keep the tools in a fixed order, so every request is identical.
        this.tools = tools.stream().collect(Collectors.toMap(
                Tool::name, Function.identity(),
                (a, b) -> a, LinkedHashMap::new));
        this.maxSteps = maxSteps;
        this.trace = trace;
    }

    public Result run(String userMessage) {
        ArrayNode messages = json.createArrayNode();
        messages.addObject()
                .put("role", "user")
                .put("content", userMessage);
        Usage usage = Usage.ZERO;

        for (int step = 1; step <= maxSteps; step++) {
            JsonNode response = client.send(request(messages));
            usage = usage.plus(Usage.from(response));
            String stopReason = response.path("stop_reason").asString();
            trace.accept("step %d: stop_reason=%s".formatted(
                    step, stopReason));

            // Keep the model's whole reply, including any thinking blocks.
            messages.addObject()
                    .put("role", "assistant")
                    .set("content", response.path("content"));

            if (!"tool_use".equals(stopReason)) {
                return new Result(text(response), stopReason, step, usage);
            }
            messages.add(runTools(response.path("content")));
        }
        throw new TooManyStepsException(maxSteps, usage);
    }

    private ObjectNode request(ArrayNode messages) {
        ObjectNode body = json.createObjectNode()
                .put("model", config.model())
                .put("max_tokens", config.maxTokens())
                .put("system", systemPrompt);
        ArrayNode toolList = body.putArray("tools");
        for (Tool tool : tools.values()) {
            toolList.addObject()
                    .put("name", tool.name())
                    .put("description", tool.description())
                    .set("input_schema", tool.inputSchema());
        }
        body.set("messages", messages);
        return body;
    }

    /** Runs every tool_use block; all results go back in ONE message. */
    private ObjectNode runTools(JsonNode content) {
        ObjectNode userTurn = json.createObjectNode().put("role", "user");
        ArrayNode results = userTurn.putArray("content");
        for (JsonNode block : content) {
            if (!"tool_use".equals(block.path("type").asString())) {
                continue;
            }
            String name = block.path("name").asString();
            JsonNode input = block.path("input");
            trace.accept("  tool call: %s %s".formatted(name, input));

            ObjectNode result = results.addObject()
                    .put("type", "tool_result")
                    .put("tool_use_id", block.path("id").asString());
            Tool tool = tools.get(name); // only tools we advertised
            if (tool == null) {
                result.put("content", "Unknown tool: " + name)
                        .put("is_error", true);
                continue;
            }
            try {
                String output = tool.handler().apply(input);
                trace.accept("  tool result: " + output);
                result.put("content", output);
            } catch (RuntimeException e) {
                result.put("content", "Tool failed: " + e.getMessage())
                        .put("is_error", true);
            }
        }
        return userTurn;
    }

    private static String text(JsonNode response) {
        StringBuilder text = new StringBuilder();
        for (JsonNode block : response.path("content")) {
            if ("text".equals(block.path("type").asString())) {
                text.append(block.path("text").asString());
            }
        }
        return text.toString().strip();
    }

    /** The model kept asking for tools after maxSteps round trips. */
    public static class TooManyStepsException extends RuntimeException {
        private final transient Usage usage;

        public TooManyStepsException(int maxSteps, Usage usage) {
            super("Stopped after " + maxSteps + " steps");
            this.usage = usage;
        }

        public Usage usage() {
            return usage;
        }
    }
}
