package com.rajkumarpanda.agents.ops;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Wraps a host-side file tool so that the model works with /workspace
 * paths only: "filePath" is mapped to the host before the call, and host
 * paths in the result are mapped back.
 */
final class WorkspacePaths implements ToolCallback {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ToolCallback delegate;
    private final OpsWorkspace workspace;
    private final Pattern hostPaths;

    WorkspacePaths(ToolCallback delegate, OpsWorkspace workspace) {
        this.delegate = delegate;
        this.workspace = workspace;
        // The host root, followed by any path characters. Results are JSON
        // strings, so on Windows the backslashes arrive doubled.
        String root = workspace.root().toString();
        this.hostPaths = Pattern.compile("(" + Pattern.quote(
                root.replace("\\", "\\\\")) + "|" + Pattern.quote(root)
                + ")[\\\\/\\w.-]*");
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        JsonNode input = JSON.readTree(toolInput);
        if (input instanceof ObjectNode object && object.has("filePath")) {
            object.put("filePath",
                    workspace.toHost(object.get("filePath").asString()));
        }
        String result = delegate.call(JSON.writeValueAsString(input),
                toolContext);
        // Results and errors can name the host path: hide it again.
        return hostPaths.matcher(result).replaceAll(found ->
                Matcher.quoteReplacement(workspace.display(
                        found.group().replace("\\\\", "\\"))));
    }
}
