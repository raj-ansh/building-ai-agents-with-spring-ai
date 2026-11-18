package com.rajkumarpanda.agents.desk;

import java.util.List;

import org.springframework.ai.mcp.annotation.McpToolListChanged;
import org.springframework.stereotype.Component;

import io.modelcontextprotocol.spec.McpSchema;

/** Tells the person at the desk when kartly-orders changes its tools. */
@Component
class KartlyToolChanges {

    private final StaffConsole console;

    KartlyToolChanges(StaffConsole console) {
        this.console = console;
    }

    @McpToolListChanged(clients = "kartly-orders")
    public void toolsChanged(List<McpSchema.Tool> tools) {
        // Spring AI refreshes the agent's tool list by itself; the
        // allowlist still decides which of these the model sees.
        console.show("[kartly-orders now offers: " + tools.stream()
                .map(McpSchema.Tool::name).toList() + "]");
    }
}
