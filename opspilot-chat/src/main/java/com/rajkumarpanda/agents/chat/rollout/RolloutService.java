package com.rajkumarpanda.agents.chat.rollout;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.chat.AgentResponse;
import com.rajkumarpanda.agents.chat.ConversationService;
import com.rajkumarpanda.agents.tools.SupportTools;

/**
 * Chapter 23: one turn of a customer conversation, by rollout stage.
 * Live customers get the agent. The others get a person; in shadow mode
 * the agent drafts an answer in the background, for staff only.
 */
@Service
@EnableConfigurationProperties(RolloutProperties.class)
public class RolloutService {

    private static final Logger log =
            LoggerFactory.getLogger(RolloutService.class);

    private final ConversationService conversations;
    private final RolloutGate gate;
    private final HandoverLog handovers;
    private final TaskExecutor background;

    public RolloutService(ConversationService conversations,
            RolloutGate gate, HandoverLog handovers,
            @Qualifier("applicationTaskExecutor") TaskExecutor background) {
        this.conversations = conversations;
        this.gate = gate;
        this.handovers = handovers;
        this.background = background;
    }

    public AgentResponse send(Long customerId, String conversationId,
            String message) {
        if (gate.isLive(customerId)) {
            return conversations.send(customerId, conversationId, message);
        }
        long id = handovers.open(customerId, message);
        if (gate.shadow()) {
            background.execute(() ->
                    rehearse(id, customerId, conversationId, message));
        }
        return new AgentResponse(SupportTools.HANDOVER_MESSAGE, null, 0, 0);
    }

    private void rehearse(long id, Long customerId, String conversationId,
            String message) {
        List<String> wanted = new CopyOnWriteArrayList<>();
        try {
            AgentResponse draft = conversations.rehearse(customerId,
                    shadowId(conversationId), message, wanted::add);
            handovers.draft(id, draft, wanted);
        } catch (RuntimeException e) {
            // A missing draft costs staff nothing; they answer anyway.
            log.warn("No draft for handover {}: {}", id, e.toString());
        }
    }

    /**
     * The shadow run has its own memory. The customer never saw its
     * answers, so the real conversation must not remember them.
     */
    static String shadowId(String conversationId) {
        return UUID.nameUUIDFromBytes(("shadow:" + conversationId)
                .getBytes(StandardCharsets.UTF_8)).toString();
    }
}
