package com.rajkumarpanda.agents.chat;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.chat.observe.CallTags;
import com.rajkumarpanda.agents.tools.OrderTools;
import com.rajkumarpanda.agents.tools.RefundTools;
import com.rajkumarpanda.agents.tools.SupportHoursTool;
import com.rajkumarpanda.agents.tools.SupportTools;

/**
 * The first real agent: the model decides which tools to call, in which
 * order, and when it is done. Spring AI runs the loop.
 */
@Service
public class AgentService {

    static final String GAVE_UP = "Sorry, I could not finish this request. "
            + "Please try again, or ask for a member of our support team.";

    private static final Logger log =
            LoggerFactory.getLogger(AgentService.class);

    private final ChatClient chatClient;
    private final OrderTools orderTools;
    private final SupportTools supportTools;
    private final RefundTools refundTools;
    private final ToolCallback supportHours;

    public AgentService(ChatClient chatClient, PromptLibrary prompts,
            OrderTools orderTools, SupportTools supportTools,
            RefundTools refundTools,
            @Value("${opspilot.support.hours}") String hours) {
        this.chatClient = chatClient.mutate()
                .defaultSystem(prompts.get(PromptLibrary.AGENT_SYSTEM))
                .defaultAdvisors(a -> a.param(CallTags.FEATURE, "agent"))
                .build();
        this.orderTools = orderTools;
        this.supportTools = supportTools;
        this.refundTools = refundTools;
        this.supportHours = SupportHoursTool.create(hours);
    }

    // Chapter 21: a limit on turns at the same time. Beyond it, 503.
    @ConcurrencyLimit(
            limitString = "${opspilot.reliability.max-concurrent-turns}",
            policy = ConcurrencyLimit.ThrottlePolicy.REJECT)
    public AgentResponse handle(Long customerId, String message) {
        return toResponse(customerId, chatClient.prompt()
                .user(message)
                .tools(orderTools, supportTools, refundTools, supportHours)
                .toolContext(Map.of(OrderTools.CUSTOMER_ID, customerId))
                .call()
                .chatResponse());
    }

    static AgentResponse toResponse(Long customerId, ChatResponse response) {
        Generation result = response.getResult();
        String answer = result.getOutput().getText();
        if (ToolCallLimitExceededException.FINISH_REASON.equals(
                result.getMetadata().getFinishReason())) {
            // Spring AI stopped the loop. Its message is for us, not users.
            log.warn("Tool call limit hit for customer {}: {}",
                    customerId, answer);
            answer = GAVE_UP;
        }

        Usage usage = response.getMetadata().getUsage();
        return new AgentResponse(answer,
                response.getMetadata().getModel(),
                usage.getPromptTokens(),
                usage.getCompletionTokens());
    }
}
