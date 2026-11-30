package com.rajkumarpanda.agents.chat.observe;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientMessageAggregator;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.core.Ordered;

import com.rajkumarpanda.agents.tools.OrderTools;

import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

/**
 * Checks the customer's daily budget before every model call and counts
 * the tokens after it. It runs inside the tool loop (+ 300), so a long
 * turn is stopped between two steps, not only before the next turn.
 */
public class BudgetAdvisor implements CallAdvisor, StreamAdvisor {

    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 400;

    public static final String FINISH_REASON = "budget";

    public static final String SPENT = "You have reached today's limit for "
            + "this assistant. Please try again tomorrow, or email our "
            + "support team.";

    private static final Logger log =
            LoggerFactory.getLogger(BudgetAdvisor.class);

    private final TokenBudget budget;

    public BudgetAdvisor(TokenBudget budget) {
        this.budget = budget;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request,
            CallAdvisorChain chain) {
        Long customer = customer(request);
        if (customer == null) {
            return chain.nextCall(request);
        }
        if (budget.isSpent(customer)) {
            return refusal(request, customer);
        }
        ChatClientResponse response = chain.nextCall(request);
        count(customer, response);
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request,
            StreamAdvisorChain chain) {
        Long customer = customer(request);
        if (customer == null) {
            return chain.nextStream(request);
        }
        // Both database calls block, so they get a thread that may block.
        return Flux.defer(() -> budget.isSpent(customer)
                        ? Flux.just(refusal(request, customer))
                        : new ChatClientMessageAggregator()
                                .aggregateChatClientResponse(
                                        chain.nextStream(request).publishOn(
                                                Schedulers.boundedElastic()),
                                        all -> count(customer, all)))
                .subscribeOn(Schedulers.boundedElastic());
    }

    /** From the tool context, which only the server fills (Chapter 6). */
    private static Long customer(ChatClientRequest request) {
        return request.prompt().getOptions()
                instanceof ToolCallingChatOptions options
                && options.getToolContext() != null
                && options.getToolContext().get(OrderTools.CUSTOMER_ID)
                        instanceof Long id ? id : null;
    }

    private void count(Long customer, ChatClientResponse response) {
        ChatResponse reply = response.chatResponse();
        if (reply != null && reply.getMetadata().getUsage() != null) {
            budget.add(customer,
                    reply.getMetadata().getUsage().getTotalTokens());
        }
    }

    private static ChatClientResponse refusal(ChatClientRequest request,
            Long customer) {
        log.warn("Daily token budget of customer {} is spent", customer);
        Generation text = new Generation(new AssistantMessage(SPENT),
                ChatGenerationMetadata.builder()
                        .finishReason(FINISH_REASON).build());
        return ChatClientResponse.builder()
                .chatResponse(new ChatResponse(List.of(text)))
                .context(request.context())
                .build();
    }

    @Override
    public String getName() {
        return "BudgetAdvisor";
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
