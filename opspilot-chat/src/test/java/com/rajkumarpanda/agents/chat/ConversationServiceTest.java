package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.memory.ConversationIds;
import com.rajkumarpanda.agents.memory.CustomerPreferences;
import com.rajkumarpanda.agents.memory.PreferenceKey;
import com.rajkumarpanda.agents.tools.SupportTools;

/** Memory with the real advisors and PostgreSQL, and a scripted model. */
@SpringBootTest(properties = { "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none" })
@Import({ PostgresTestContainer.class, AgentServiceTest.Model.class })
class ConversationServiceTest {

    @Autowired
    ConversationService conversations;

    @Autowired
    ScriptedChatModel model;

    @Autowired
    ChatMemory memory;

    @Autowired
    CustomerPreferences preferences;

    static List<MessageType> types(Prompt prompt) {
        return prompt.getInstructions().stream()
                .map(Message::getMessageType).toList();
    }

    @Test
    void theSecondTurnSeesTheFirst() {
        String id = ConversationIds.newConversation();
        model.script(text("Hello Asha."));

        conversations.send(1L, id, "My name is Asha.");
        conversations.send(1L, id, "What is my name?");

        assertThat(model.prompts.getLast().getInstructions())
                .extracting(Message::getText)
                .contains("My name is Asha.", "Hello Asha.",
                        "What is my name?");
    }

    @Test
    void anotherCustomerWithTheSameIdSeesNothing() {
        String id = ConversationIds.newConversation();
        model.script(text("Hello."));

        conversations.send(1L, id, "My secret is 1234.");
        conversations.send(2L, id, "What is my secret?");

        assertThat(model.prompts.getLast().getInstructions())
                .extracting(Message::getText)
                .doesNotContain("My secret is 1234.");
    }

    @Test
    void aReturnDirectAnswerIsRemembered() {
        String id = ConversationIds.newConversation();
        model.script(
                toolCall("escalateToHuman", "{\"reason\": \"Asked\"}"),
                text("We are closed on Saturdays."));

        conversations.send(1L, id, "I want a person");
        conversations.send(1L, id, "Do you work on Saturdays?");

        assertThat(model.prompts.getLast().getInstructions())
                .extracting(Message::getText)
                .contains("I want a person", SupportTools.HANDOVER_MESSAGE);
    }

    @Test
    void memoryKeepsTheAnswerButNotTheToolCalls() {
        String id = ConversationIds.newConversation();
        model.script(
                toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("Your table lamp was delivered."));

        conversations.send(1L, id, "Where is my lamp?");

        // Inside the turn, the model saw the tool result.
        assertThat(types(model.prompts.getLast()))
                .contains(MessageType.TOOL);
        // After the turn, memory holds only the question and the answer.
        assertThat(memory.get(ConversationIds.memoryId(1L, id)))
                .extracting(Message::getMessageType)
                .containsExactly(MessageType.USER, MessageType.ASSISTANT);
    }

    @Test
    void savedPreferencesReachTheSystemPrompt() {
        model.script(
                toolCall("rememberPreference", """
                        {"key": "DELIVERY_SLOT", "value": "EVENING"}"""),
                text("I will remember that."));
        conversations.send(3L, ConversationIds.newConversation(),
                "Please remember that I like evening deliveries.");
        assertThat(preferences.of(3L))
                .containsEntry(PreferenceKey.DELIVERY_SLOT, "EVENING");

        model.script(text("Hello again."));
        conversations.send(3L, ConversationIds.newConversation(), "Hello");

        // Chapter 20: in a second system message, after the fixed one.
        List<Message> prompt = model.prompts.getLast().getInstructions();
        assertThat(prompt.get(0).getText()).doesNotContain("EVENING");
        assertThat(prompt.get(1).getMessageType())
                .isEqualTo(MessageType.SYSTEM);
        assertThat(prompt.get(1).getText())
                .contains("preferred delivery time: EVENING");
    }

    @Test
    void theModelCannotStoreSomethingOffTheAllowList() {
        model.script(
                toolCall("rememberPreference", """
                        {"key": "HOME_ADDRESS", "value": "12 Lake Road"}"""),
                text("I cannot remember that."));

        conversations.send(2L, ConversationIds.newConversation(),
                "Remember my address, 12 Lake Road.");

        assertThat(model.lastToolResponses().getFirst().responseData())
                .contains("Not saved");
        assertThat(preferences.of(2L)).isEmpty();
    }
}
