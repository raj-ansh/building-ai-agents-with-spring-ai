package com.rajkumarpanda.agents.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.tools.OrderTools;
import com.rajkumarpanda.agents.tools.RefundTools;

/**
 * An agent that drives the tool loop itself, so it can stop BEFORE a tool
 * runs. Tools that change data wait for the customer to say yes.
 */
@Service
public class ConfirmingAgentService {

    static final Set<String> NEEDS_CONFIRMATION = Set.of("requestRefund");

    static final String PLEASE_CONFIRM = "I can send your refund request "
            + "to our support team. Shall I go ahead?";

    private final ChatClient chatClient;
    private final ToolCallingManager toolCallingManager;
    private final OrderTools orderTools;
    private final RefundTools refundTools;

    public ConfirmingAgentService(ChatClient chatClient, PromptLibrary prompts,
            ToolCallingManager toolCallingManager, OrderTools orderTools,
            RefundTools refundTools) {
        this.chatClient = chatClient.mutate()
                .defaultSystem(prompts.get(PromptLibrary.AGENT_SYSTEM))
                .build();
        this.toolCallingManager = toolCallingManager;
        this.orderTools = orderTools;
        this.refundTools = refundTools;
    }

    public ConfirmingResponse handle(Long customerId, String message,
            boolean confirmed) {
        List<String> toolCalls = new ArrayList<>();
        Prompt prompt = new Prompt(List.of(new UserMessage(message)),
                options(customerId).build());
        ChatResponse response = send(prompt.getInstructions(), customerId);

        while (response.hasToolCalls()) {
            List<ToolCall> requested =
                    response.getResult().getOutput().getToolCalls();
            requested.forEach(call -> toolCalls.add(call.name()));

            // The whole point of the manual loop: we look BEFORE we run.
            if (!confirmed && requested.stream().anyMatch(
                    call -> NEEDS_CONFIRMATION.contains(call.name()))) {
                return new ConfirmingResponse(
                        PLEASE_CONFIRM, toolCalls, true);
            }

            ToolExecutionResult result;
            try {
                result = toolCallingManager.executeToolCalls(prompt, response);
            } catch (ToolCallLimitExceededException e) {
                // Without the advisor, the limit really is an exception.
                return new ConfirmingResponse(
                        AgentService.GAVE_UP, toolCalls, false);
            }
            prompt = new Prompt(result.conversationHistory(),
                    options(customerId).build());
            response = send(prompt.getInstructions(), customerId);
        }
        return new ConfirmingResponse(
                response.getResult().getOutput().getText(), toolCalls, false);
    }

    private ChatResponse send(List<Message> messages, Long customerId) {
        return chatClient.prompt()
                .messages(messages)
                .options(options(customerId))
                .advisors(AdvisorParams.toolCallingAdvisorAutoRegister(false))
                .call()
                .chatResponse();
    }

    private ToolCallingChatOptions.Builder<?> options(Long customerId) {
        return ToolCallingChatOptions.builder()
                .toolCallbacks(ToolCallbacks.from(orderTools, refundTools))
                .toolContext(OrderTools.CUSTOMER_ID, customerId);
    }
}
