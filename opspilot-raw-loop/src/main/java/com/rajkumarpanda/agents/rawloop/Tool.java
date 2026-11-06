package com.rajkumarpanda.agents.rawloop;

import java.util.function.Function;

import tools.jackson.databind.JsonNode;

/**
 * A tool the model may ask us to run.
 * The model sees name, description and inputSchema. It never sees handler.
 */
public record Tool(
        String name,
        String description,
        JsonNode inputSchema,
        Function<JsonNode, String> handler) {
}
