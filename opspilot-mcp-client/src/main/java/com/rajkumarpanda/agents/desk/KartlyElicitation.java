package com.rajkumarpanda.agents.desk;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.mcp.annotation.McpElicitation;
import org.springframework.stereotype.Component;

import io.modelcontextprotocol.spec.McpSchema.ElicitFormRequest;
import io.modelcontextprotocol.spec.McpSchema.ElicitRequest;
import io.modelcontextprotocol.spec.McpSchema.ElicitResult;

/**
 * Answers questions from the kartly-orders server by asking the person
 * at the desk. Form mode only: this desk never opens links.
 */
@Component
class KartlyElicitation {

    private final StaffConsole console;

    KartlyElicitation(StaffConsole console) {
        this.console = console;
    }

    @McpElicitation(clients = "kartly-orders")
    public ElicitResult elicit(ElicitRequest request) {
        if (!(request instanceof ElicitFormRequest form)) {
            return new ElicitResult(ElicitResult.Action.DECLINE, null, null);
        }
        console.show("[kartly-orders asks] " + form.message());
        Map<String, Object> answers = new LinkedHashMap<>();
        for (var field : properties(form).entrySet()) {
            List<String> choices = choices(field.getValue());
            if (!choices.isEmpty()) {
                console.show("  choices: " + String.join(", ", choices));
            }
            String answer = console.ask("  " + field.getKey() + ":");
            if (answer == null || answer.isBlank()) {
                // An empty answer declines; the server must cope.
                return new ElicitResult(ElicitResult.Action.DECLINE,
                        null, null);
            }
            if (!choices.isEmpty() && !choices.contains(answer.trim())) {
                console.show("  not one of the choices; declined.");
                return new ElicitResult(ElicitResult.Action.DECLINE,
                        null, null);
            }
            answers.put(field.getKey(), answer.trim());
        }
        return new ElicitResult(ElicitResult.Action.ACCEPT, answers, null);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> properties(
            ElicitFormRequest form) {
        Object properties = form.requestedSchema().get("properties");
        return properties instanceof Map<?, ?> map
                ? (Map<String, Map<String, Object>>) map : Map.of();
    }

    /** Values from "enum", or from "oneOf" entries with a "const". */
    private static List<String> choices(Map<String, Object> schema) {
        if (schema.get("enum") instanceof List<?> values) {
            return values.stream().map(String::valueOf).toList();
        }
        if (schema.get("oneOf") instanceof List<?> options) {
            return options.stream()
                    .filter(o -> o instanceof Map<?, ?> m
                            && m.containsKey("const"))
                    .map(o -> String.valueOf(((Map<?, ?>) o).get("const")))
                    .toList();
        }
        return List.of();
    }
}
