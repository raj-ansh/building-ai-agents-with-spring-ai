package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.core.io.DefaultResourceLoader;

import com.rajkumarpanda.agents.chat.IntentClassifier.Intent;

class IntentClassifierTest {

    private final PromptLibrary prompts = new PromptLibrary(
            new DefaultResourceLoader(), new PromptProperties("v1"));

    @Test
    void sendsSystemPromptThenExamplesThenTheMessage() {
        StubChatModel model = new StubChatModel("REFUND");
        IntentClassifier classifier = new IntentClassifier(
                ChatClient.create(model), prompts);

        Intent intent = classifier.classify("My lamp arrived broken.");

        assertThat(intent).isEqualTo(Intent.REFUND);
        var messages = model.lastPrompt().getInstructions();
        assertThat(messages).hasSize(1 + 6 + 1);
        assertThat(messages.getFirst().getMessageType())
                .isEqualTo(MessageType.SYSTEM);
        assertThat(messages.get(2).getText()).isEqualTo("DELIVERY");
        assertThat(messages.getLast().getText())
                .isEqualTo("My lamp arrived broken.");
    }

    @Test
    void toleratesExtraWordsAndPunctuation() {
        assertThat(IntentClassifier.parse("REFUND.")).isEqualTo(Intent.REFUND);
        assertThat(IntentClassifier.parse("Category: delivery"))
                .isEqualTo(Intent.DELIVERY);
        assertThat(IntentClassifier.parse("I am not sure"))
                .isEqualTo(Intent.OTHER);
        assertThat(IntentClassifier.parse(null)).isEqualTo(Intent.OTHER);
    }
}
