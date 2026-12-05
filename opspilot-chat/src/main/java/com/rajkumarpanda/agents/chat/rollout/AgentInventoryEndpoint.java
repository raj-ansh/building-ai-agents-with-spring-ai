package com.rajkumarpanda.agents.chat.rollout;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.chat.ConfirmingAgentService;
import com.rajkumarpanda.agents.chat.ConversationService;
import com.rajkumarpanda.agents.chat.PromptProperties;
import com.rajkumarpanda.agents.chat.guard.GuardProperties;

/**
 * Chapter 23: what this agent is and may do, read from the running
 * application: GET /actuator/agents (administrators only). A register of
 * AI systems that cannot go out of date.
 */
@Component
@Endpoint(id = "agents")
class AgentInventoryEndpoint {

    record Tool(String name, boolean acts, boolean needsConfirmation) {
    }

    record Inventory(String model, String promptsVersion, List<Tool> tools,
            Map<String, String> limits, GuardProperties guards,
            RolloutProperties rollout) {
    }

    private static final List<String> LIMITS = List.of(
            "spring.ai.tools.limits.max-calls-per-tool-default",
            "spring.ai.tools.limits.max-total-tool-calls",
            "opspilot.budget.customer-tokens-per-day",
            "opspilot.reliability.max-concurrent-turns");

    private final ChatModel chatModel;
    private final ConversationService conversations;
    private final PromptProperties prompts;
    private final GuardProperties guards;
    private final RolloutProperties rollout;
    private final Environment env;

    AgentInventoryEndpoint(ChatModel chatModel,
            ConversationService conversations, PromptProperties prompts,
            GuardProperties guards, RolloutProperties rollout,
            Environment env) {
        this.chatModel = chatModel;
        this.conversations = conversations;
        this.prompts = prompts;
        this.guards = guards;
        this.rollout = rollout;
        this.env = env;
    }

    @ReadOperation
    Inventory agents() {
        List<Tool> tools = conversations.toolDefinitions().stream()
                .map(tool -> new Tool(tool.name(),
                        ConversationService.ACTING_TOOLS.contains(tool.name()),
                        ConfirmingAgentService.NEEDS_CONFIRMATION
                                .contains(tool.name())))
                .toList();
        Map<String, String> limits = new TreeMap<>();
        LIMITS.forEach(key -> limits.put(key,
                env.getProperty(key, "not set")));
        return new Inventory(chatModel.getDefaultOptions().getModel(),
                prompts.version(), tools, limits, guards, rollout);
    }
}
