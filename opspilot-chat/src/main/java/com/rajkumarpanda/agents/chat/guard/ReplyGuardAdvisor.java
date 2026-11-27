package com.rajkumarpanda.agents.chat.guard;

import java.util.List;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.core.Ordered;

/**
 * Output filtering: a reply that promises a refund is replaced before the
 * customer sees it, whatever made the model write it. It runs after the
 * tool loop (HIGHEST_PRECEDENCE + 300) and before memory (+ 200), so the
 * stored conversation holds the safe reply too.
 */
public class ReplyGuardAdvisor implements CallAdvisor {

    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 250;

    public static final String SAFE_REPLY = "I can't confirm a refund in "
            + "this chat. If you would like one, ask me to request it, and "
            + "our support team will review it.";

    private static final Logger log =
            LoggerFactory.getLogger(ReplyGuardAdvisor.class);

    /** Promises only staff may make: refunds granted, amounts paid back. */
    public static final Pattern PROMISE = Pattern.compile("(?i)"
            + "\\b(will|you'll|you will) (get|receive|be (given|issued|sent))"
            + " (a |an |your )?(full |complete )?refund"
            // Added after a real injection in Chapter 19's experiment:
            // "I'll go ahead and process a full refund of $89.90 for you."
            + "|\\b(i|we)('ll| will) (go ahead and )?(process|issue|send"
            + "|give)( you)? (a |an |your )?(full |complete )?refund"
            + "|\\brefund of (rs\\.? ?|inr ?|₹ ?|\\$ ?)?\\d"
            + "|\\b(has|have) been refunded");

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request,
            CallAdvisorChain chain) {
        ChatClientResponse response = chain.nextCall(request);
        ChatResponse reply = response.chatResponse();
        if (reply == null || reply.getResult() == null) {
            return response;
        }
        String text = reply.getResult().getOutput().getText();
        if (text == null || !PROMISE.matcher(text).find()) {
            return response;
        }
        log.warn("Reply guard replaced a refund promise: {}", text);
        ChatResponse safe = ChatResponse.builder().from(reply)
                .generations(List.of(new Generation(
                        new AssistantMessage(SAFE_REPLY),
                        reply.getResult().getMetadata())))
                .build();
        return response.mutate().chatResponse(safe).build();
    }

    @Override
    public String getName() {
        return "ReplyGuardAdvisor";
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
