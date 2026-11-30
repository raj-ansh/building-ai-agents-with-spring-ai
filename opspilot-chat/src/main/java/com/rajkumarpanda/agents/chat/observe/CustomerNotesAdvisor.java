package com.rajkumarpanda.agents.chat.observe;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.AdvisorChain;
import org.springframework.ai.chat.client.advisor.api.BaseAdvisor;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.core.Ordered;

/**
 * Puts text about one customer into a second system message, after the
 * fixed one. The fixed one is then the same for everybody, and a prompt
 * cache can reuse it.
 */
public class CustomerNotesAdvisor implements BaseAdvisor {

    /** The advisor parameter that holds the text. */
    public static final String NOTES = "opspilot.customer.notes";

    // After memory (+ 200), which moves only the first system message.
    static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 260;

    @Override
    public ChatClientRequest before(ChatClientRequest request,
            AdvisorChain chain) {
        if (!(request.context().get(NOTES) instanceof String notes)
                || notes.isBlank()) {
            return request;
        }
        List<Message> messages =
                new ArrayList<>(request.prompt().getInstructions());
        messages.add(1, new SystemMessage(notes.strip()));
        return request.mutate()
                .prompt(request.prompt().mutate().messages(messages).build())
                .build();
    }

    @Override
    public ChatClientResponse after(ChatClientResponse response,
            AdvisorChain chain) {
        return response;
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
