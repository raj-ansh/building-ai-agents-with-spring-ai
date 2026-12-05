package com.rajkumarpanda.agents.chat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import com.rajkumarpanda.agents.core.RefundRequest;
import com.rajkumarpanda.agents.memory.PendingToolCalls;
import com.rajkumarpanda.agents.memory.PendingToolCalls.PendingCall;
import com.rajkumarpanda.agents.tools.OrderTools;
import com.rajkumarpanda.agents.tools.RefundTools;

/**
 * An agent that drives the tool loop itself, so it can stop BEFORE a tool
 * runs. Tools that change data wait for the customer to say yes.
 */
@Service
public class ConfirmingAgentService {

    public static final Set<String> NEEDS_CONFIRMATION =
            Set.of("requestRefund");

    static final String PLEASE_CONFIRM = "I can ask our support team to "
            + "refund order %s. Reason: %s. Shall I go ahead?";

    private record RefundArguments(String orderId, String reason) {
    }

    private final ChatClient chatClient;
    private final ToolCallingManager toolCallingManager;
    private final OrderTools orderTools;
    private final RefundTools refundTools;
    private final PendingToolCalls pendingCalls;
    // The model may add fields we do not need; ignore them.
    private final JsonMapper json = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    public ConfirmingAgentService(ChatClient chatClient, PromptLibrary prompts,
            ToolCallingManager toolCallingManager, OrderTools orderTools,
            RefundTools refundTools, PendingToolCalls pendingCalls) {
        this.chatClient = chatClient.mutate()
                .defaultSystem(prompts.get(PromptLibrary.AGENT_SYSTEM))
                .build();
        this.toolCallingManager = toolCallingManager;
        this.orderTools = orderTools;
        this.refundTools = refundTools;
        this.pendingCalls = pendingCalls;
    }

    public ConfirmingResponse handle(Long customerId, String message) {
        List<String> toolCalls = new ArrayList<>();
        Prompt prompt = new Prompt(List.of(new UserMessage(message)),
                options(customerId).build());
        ChatResponse response = send(prompt.getInstructions(), customerId);

        while (response.hasToolCalls()) {
            List<ToolCall> requested =
                    response.getResult().getOutput().getToolCalls();
            requested.forEach(call -> toolCalls.add(call.name()));

            // The whole point of the manual loop: we look BEFORE we run.
            Optional<ToolCall> sensitive = requested.stream()
                    .filter(call -> NEEDS_CONFIRMATION.contains(call.name()))
                    .findFirst();
            if (sensitive.isPresent()) {
                return waitForYes(customerId, sensitive.get(), toolCalls);
            }

            ToolExecutionResult result;
            try {
                result = toolCallingManager.executeToolCalls(prompt, response);
            } catch (ToolCallLimitExceededException e) {
                // Without the advisor, the limit really is an exception.
                return new ConfirmingResponse(
                        AgentService.GAVE_UP, toolCalls, false, null);
            }
            prompt = new Prompt(result.conversationHistory(),
                    options(customerId).build());
            response = send(prompt.getInstructions(), customerId);
        }
        return new ConfirmingResponse(
                response.getResult().getOutput().getText(), toolCalls,
                false, null);
    }

    private ConfirmingResponse waitForYes(Long customerId, ToolCall call,
            List<String> toolCalls) {
        UUID id = pendingCalls.save(customerId, call.name(), call.arguments());
        RefundArguments args =
                json.readValue(call.arguments(), RefundArguments.class);
        return new ConfirmingResponse(
                PLEASE_CONFIRM.formatted(args.orderId(), args.reason()),
                toolCalls, true, id);
    }

    /** Runs exactly the stored call. The model is not asked again. */
    public ConfirmingResponse confirm(Long customerId, UUID pendingCallId) {
        PendingCall call = pendingCalls.take(customerId, pendingCallId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Nothing to confirm"));
        ToolCallback tool = Arrays.stream(ToolCallbacks.from(refundTools))
                .filter(t -> t.getToolDefinition().name()
                        .equals(call.toolName()))
                .findFirst()
                .orElseThrow();
        String result = tool.call(call.arguments(), new ToolContext(
                Map.of(OrderTools.CUSTOMER_ID, customerId)));
        RefundRequest refund =
                json.readValue(result, RefundRequest.class);
        return new ConfirmingResponse(refund.message(),
                List.of(call.toolName()), false, null);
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
