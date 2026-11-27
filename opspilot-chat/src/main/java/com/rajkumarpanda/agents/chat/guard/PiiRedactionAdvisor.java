package com.rajkumarpanda.agents.chat.guard;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.core.Ordered;

import reactor.core.publisher.Flux;

/**
 * Redacts the customer's message before any other advisor sees it. It
 * runs before the memory advisor (HIGHEST_PRECEDENCE + 200), so the
 * stored conversation never contains the card number either.
 */
public class PiiRedactionAdvisor implements CallAdvisor, StreamAdvisor {

    public static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 100;

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request,
            CallAdvisorChain chain) {
        return chain.nextCall(redacted(request));
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request,
            StreamAdvisorChain chain) {
        return chain.nextStream(redacted(request));
    }

    static ChatClientRequest redacted(ChatClientRequest request) {
        return request.mutate()
                .prompt(request.prompt().augmentUserMessage(user -> user
                        .mutate().text(PiiRedactor.redact(user.getText()))
                        .build()))
                .build();
    }

    @Override
    public String getName() {
        return "PiiRedactionAdvisor";
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
