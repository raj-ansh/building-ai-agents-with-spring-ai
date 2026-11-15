package com.rajkumarpanda.agents.chat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.knowledge.PolicySearchTools;
import com.rajkumarpanda.agents.memory.ConversationIds;
import com.rajkumarpanda.agents.memory.CustomerPreferences;
import com.rajkumarpanda.agents.memory.PreferenceTools;
import com.rajkumarpanda.agents.tools.OrderTools;
import com.rajkumarpanda.agents.tools.RefundTools;
import com.rajkumarpanda.agents.tools.SupportHoursTool;
import com.rajkumarpanda.agents.tools.SupportTools;

/** The agent with memory: one call per turn of a conversation. */
@Service
public class ConversationService {

    private final ChatClient chatClient;
    private final String systemPrompt;
    private final CustomerPreferences preferences;
    private final Object[] tools;

    public ConversationService(ChatClient chatClient, PromptLibrary prompts,
            Advisor conversationMemory, CustomerPreferences preferences,
            OrderTools orderTools, SupportTools supportTools,
            RefundTools refundTools, PreferenceTools preferenceTools,
            PolicySearchTools policySearch,
            @Value("${opspilot.support.hours}") String hours) {
        this.chatClient = chatClient.mutate()
                .defaultAdvisors(conversationMemory)
                .build();
        this.systemPrompt = read(prompts);
        this.preferences = preferences;
        ToolCallback supportHours = SupportHoursTool.create(hours);
        this.tools = new Object[] { orderTools, supportTools, refundTools,
                supportHours, preferenceTools, policySearch };
    }

    public AgentResponse send(Long customerId, String conversationId,
            String message) {
        return AgentService.toResponse(customerId, chatClient.prompt()
                .system(systemPrompt + preferences.asPromptText(customerId))
                .user(message)
                .tools(tools)
                .toolContext(Map.of(OrderTools.CUSTOMER_ID, customerId))
                .advisors(a -> a.params(ConversationIds.advisorParams(
                        customerId, conversationId)))
                .call()
                .chatResponse());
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
