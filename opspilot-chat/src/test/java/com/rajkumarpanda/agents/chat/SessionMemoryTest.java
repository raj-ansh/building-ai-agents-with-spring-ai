package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.memory.ConversationIds;

/** The community session store, on the same service and tables. */
@SpringBootTest(properties = {
        "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none",
        "opspilot.memory.store=session",
        "opspilot.memory.compact-after-turns=3",
        "opspilot.memory.keep-events=3" })
@Import({ PostgresTestContainer.class, AgentServiceTest.Model.class })
class SessionMemoryTest {

    @Autowired
    ConversationService conversations;

    @Autowired
    ScriptedChatModel model;

    @Autowired
    SessionService sessions;

    @Test
    void keepsToolCallsAndSendsThemOnTheNextTurn() {
        String id = ConversationIds.newConversation();
        model.script(
                toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("Your table lamp was delivered."),
                text("It cost what the order says."));

        conversations.send(1L, id, "Where is my lamp?");
        conversations.send(1L, id, "How much was it?");

        assertThat(sessions.getMessages(ConversationIds.memoryId(1L, id)))
                .extracting(Message::getMessageType)
                .containsExactly(MessageType.USER, MessageType.ASSISTANT,
                        MessageType.TOOL, MessageType.ASSISTANT,
                        MessageType.USER, MessageType.ASSISTANT);
        assertThat(ConversationServiceTest.types(model.prompts.getLast()))
                .contains(MessageType.TOOL);
    }

    @Test
    void aReturnDirectToolLeavesHalfACallInTheSession() {
        String id = ConversationIds.newConversation();
        model.script(
                toolCall("escalateToHuman", "{\"reason\": \"Asked\"}"),
                text("We are closed on Saturdays."));

        conversations.send(1L, id, "I want a person");
        conversations.send(1L, id, "Do you work on Saturdays?");

        // Stored: the call, but not its result and not the handover text.
        List<Message> stored = sessions.getMessages(
                ConversationIds.memoryId(1L, id));
        assertThat(stored).extracting(Message::getMessageType)
                .containsExactly(MessageType.USER, MessageType.ASSISTANT,
                        MessageType.USER, MessageType.ASSISTANT);
        assertThat(((AssistantMessage) stored.get(1)).hasToolCalls())
                .isTrue();
        // The next turn drops the half call: the model never sees the
        // handover.
        assertThat(ConversationServiceTest.types(model.prompts.getLast()))
                .containsExactly(MessageType.SYSTEM, MessageType.USER,
                        MessageType.USER);
    }

    @Test
    void summarisesOldTurnsAndKeepsThemArchived() {
        String id = ConversationIds.newConversation();
        model.script(text("A short reply."));

        for (int turn = 1; turn <= 4; turn++) {
            conversations.send(1L, id, "Question " + turn);
        }

        String memoryId = ConversationIds.memoryId(1L, id);
        assertThat(sessions.getActiveMessages(memoryId).size())
                .isLessThan(sessions.getMessages(memoryId).size());
        assertThat(sessions.getEvents(memoryId))
                .anyMatch(SessionEvent::isSynthetic);
    }

    @Test
    void aSessionBelongsToOneCustomer() {
        String id = ConversationIds.newConversation();
        model.script(text("Hello."));
        conversations.send(1L, id, "Hello");

        // Customer 2 gets a different memory ID, so a new, empty session.
        conversations.send(2L, id, "Hello");

        assertThat(sessions.findById(ConversationIds.memoryId(2L, id)).userId())
                .isEqualTo(ConversationIds.owner(2L));
        assertThatThrownBy(() -> ConversationIds.memoryId(2L, "bad id"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
