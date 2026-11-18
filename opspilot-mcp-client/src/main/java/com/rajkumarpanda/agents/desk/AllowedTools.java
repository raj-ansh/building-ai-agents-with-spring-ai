package com.rajkumarpanda.agents.desk;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.McpConnectionInfo;
import org.springframework.ai.mcp.McpToolFilter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import io.modelcontextprotocol.spec.McpSchema;

/**
 * Only tools named in opspilot.desk.allowed-tools reach the model. A new
 * tool on a server stays invisible until someone adds it here.
 */
@Component
@ConfigurationProperties("opspilot.desk")
class AllowedTools implements McpToolFilter {

    private static final Logger log =
            LoggerFactory.getLogger(AllowedTools.class);

    /** Connection name -> tool names. */
    private Map<String, List<String>> allowedTools = Map.of();

    @Override
    public boolean test(McpConnectionInfo connection, McpSchema.Tool tool) {
        // The title is this client's own connection name. The server's
        // name (in initializeResult) is chosen by the server itself.
        String connectionName = connection.clientInfo().title();
        boolean allowed = allowedTools
                .getOrDefault(connectionName, List.of())
                .contains(tool.name());
        if (!allowed) {
            log.info("Ignoring tool {} from {}: not allowed",
                    tool.name(), connectionName);
        }
        return allowed;
    }

    public Map<String, List<String>> getAllowedTools() {
        return allowedTools;
    }

    public void setAllowedTools(Map<String, List<String>> allowedTools) {
        this.allowedTools = allowedTools;
    }
}
