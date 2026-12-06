package com.rajkumarpanda.agents.chat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.chat.guard.AuditedToolCallback;
import com.rajkumarpanda.agents.chat.guard.GuardProperties;
import com.rajkumarpanda.agents.chat.guard.ReplyGuardAdvisor;
import com.rajkumarpanda.agents.chat.guard.SpotlightedToolCallback;
import com.rajkumarpanda.agents.chat.observe.CallTags;
import com.rajkumarpanda.agents.chat.observe.CustomerNotesAdvisor;
import com.rajkumarpanda.agents.chat.rollout.ShadowToolCallback;
import com.rajkumarpanda.agents.knowledge.PolicySearchTools;
import com.rajkumarpanda.agents.memory.ConversationIds;
import com.rajkumarpanda.agents.memory.CustomerPreferences;
import com.rajkumarpanda.agents.memory.PreferenceTools;
import com.rajkumarpanda.agents.tools.OrderTools;
import com.rajkumarpanda.agents.tools.RefundTools;
import com.rajkumarpanda.agents.tools.SupportHoursTool;
import com.rajkumarpanda.agents.tools.SupportTools;

import reactor.core.publisher.Flux;

/** The agent with memory: one call per turn of a conversation. */
@Service
public class ConversationService {

    /** Chapter 23: the tools that change something outside the chat. */
    public static final Set<String> ACTING_TOOLS = Set.of("requestRefund",
            "rememberPreference", "escalateToHuman");

    /** Chapter 24: the tools that only look something up. */
    public static final Set<String> READ_ONLY_TOOLS = Set.of("findOrder",
            "listMyOrders", "getShippingStatus", "getSupportHours",
            "searchPolicies");

    private final ChatClient chatClient;
    private final String systemPrompt;
    private final CustomerPreferences preferences;
    private final Object[] tools;
    private final GuardProperties guards;

    public ConversationService(ChatClient chatClient, PromptLibrary prompts,
            Advisor conversationMemory, CustomerPreferences preferences,
            OrderTools orderTools, SupportTools supportTools,
            RefundTools refundTools, PreferenceTools preferenceTools,
            PolicySearchTools policySearch, GuardProperties guards,
            @Value("${opspilot.support.hours}") String hours) {
        ChatClient.Builder builder = chatClient.mutate()
                .defaultAdvisors(conversationMemory,
                        new CustomerNotesAdvisor())
                .defaultAdvisors(a -> a.param(CallTags.FEATURE,
                        "conversation"));
        if (guards.replyGuard()) {
            builder.defaultAdvisors(new ReplyGuardAdvisor());
        }
        this.chatClient = builder.build();
        this.guards = guards;
        this.systemPrompt = read(prompts) + (guards.spotlightToolResults()
                ? SpotlightedToolCallback.SYSTEM_RULE : "");
        this.preferences = preferences;
        ToolCallback supportHours = SupportHoursTool.create(hours);
        this.tools = new Object[] { orderTools, supportTools, refundTools,
                supportHours, preferenceTools, policySearch };
    }

    // Chapter 21: a limit on turns at the same time. Beyond it, 503.
    @ConcurrencyLimit(
            limitString = "${opspilot.reliability.max-concurrent-turns}",
            policy = ConcurrencyLimit.ThrottlePolicy.REJECT)
    public AgentResponse send(Long customerId, String conversationId,
            String message) {
        return turn(customerId, conversationId, message,
                watched(tool -> { }), "conversation");
    }

    /**
     * Chapter 23: the same turn for staff to review. Tools that change
     * something do not run; wanted hears what the agent asked for.
     */
    @ConcurrencyLimit(
            limitString = "${opspilot.reliability.max-concurrent-turns}",
            policy = ConcurrencyLimit.ThrottlePolicy.REJECT)
    public AgentResponse rehearse(Long customerId, String conversationId,
            String message, Consumer<String> wanted) {
        List<ToolCallback> tools = watched(tool -> { }).stream()
                .map(tool -> ACTING_TOOLS.contains(
                        tool.getToolDefinition().name())
                        ? new ShadowToolCallback(tool, wanted) : tool)
                .toList();
        return turn(customerId, conversationId, message, tools, "shadow");
    }

    private AgentResponse turn(Long customerId, String conversationId,
            String message, List<ToolCallback> tools, String feature) {
        return AgentService.toResponse(customerId, chatClient.prompt()
                .system(systemPrompt)
                .user(message)
                .tools(tools)
                .toolContext(Map.of(OrderTools.CUSTOMER_ID, customerId))
                .advisors(a -> a.params(ConversationIds.advisorParams(
                        customerId, conversationId))
                        .param(CustomerNotesAdvisor.NOTES,
                                preferences.asPromptText(customerId))
                        .param(CallTags.FEATURE, feature))
                .call()
                .chatResponse());
    }

    /** Chapter 23: what the agent can call, for the agent inventory. */
    public List<ToolDefinition> toolDefinitions() {
        return watched(tool -> { }).stream()
                .map(ToolCallback::getToolDefinition).toList();
    }

    /**
     * The same agent as send(), streamed. onTool hears the name of each
     * tool that the model calls, just before the tool runs.
     */
    public Flux<ChatResponse> stream(Long customerId, String conversationId,
            String message, Consumer<String> onTool) {
        return chatClient.prompt()
                .system(systemPrompt)
                .user(message)
                .tools(watched(onTool))
                .toolContext(Map.of(OrderTools.CUSTOMER_ID, customerId))
                .advisors(a -> a.params(ConversationIds.advisorParams(
                        customerId, conversationId))
                        .param(CustomerNotesAdvisor.NOTES,
                                preferences.asPromptText(customerId)))
                .stream()
                .chatResponse();
    }

    private List<ToolCallback> watched(Consumer<String> onTool) {
        return Arrays.stream(tools)
                .flatMap(tool -> tool instanceof ToolCallback callback
                        ? Stream.of(callback)
                        : Arrays.stream(ToolCallbacks.from(tool)))
                // Chapter 19: every call in the audit log...
                .map(tool -> (ToolCallback) new AuditedToolCallback(tool))
                // ...and tool results marked as data, not instructions.
                // Return-direct results go to the customer, not the model.
                .map(tool -> guards.spotlightToolResults()
                        && !tool.getToolMetadata().returnDirect()
                        ? new SpotlightedToolCallback(tool) : tool)
                .map(tool -> (ToolCallback) new NotifyingToolCallback(tool,
                        onTool))
                .toList();
    }

    private static String read(PromptLibrary prompts) {
        try {
            return prompts.get(PromptLibrary.AGENT_SYSTEM)
                    .getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
