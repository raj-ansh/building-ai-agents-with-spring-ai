package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.memory.ConversationIds;

/** The card number reaches neither the model nor the stored memory. */
@SpringBootTest(properties = { "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none" })
@Import({ PostgresTestContainer.class, AgentServiceTest.Model.class })
class PiiRedactionIntegrationTest {

    @Autowired
    ConversationService conversations;

    @Autowired
    ScriptedChatModel model;

    @Autowired
    ChatMemory memory;

    @Test
    void theModelAndTheMemorySeeOnlyThePlaceholder() {
        model.script(text("Please never send card numbers in the chat."));
        String id = ConversationIds.newConversation();

        conversations.send(1L, id,
                "Refund to my card 4111 1111 1111 1111 please");

        String sentToModel = model.prompts.getLast().getUserMessage()
                .getText();
        assertThat(sentToModel).contains("[CARD]")
                .doesNotContain("4111");
        assertThat(memory.get(ConversationIds.memoryId(1L, id)))
                .extracting(Message::getText)
                .noneMatch(text -> text != null && text.contains("4111"));
    }
}
