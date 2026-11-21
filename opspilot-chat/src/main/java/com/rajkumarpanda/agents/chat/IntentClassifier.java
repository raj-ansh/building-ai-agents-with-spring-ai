package com.rajkumarpanda.agents.chat;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.stereotype.Service;

/** Sorts a support message into one intent, guided by a few examples. */
@Service
public class IntentClassifier {

    public enum Intent { DELIVERY, REFUND, PRODUCT, OTHER }

    /** Few-shot examples: a question and the answer we want, in pairs. */
    public static final List<Message> EXAMPLES = List.of(
            new UserMessage("My parcel was due on Monday. Where is it?"),
            new AssistantMessage("DELIVERY"),
            new UserMessage("The mug arrived cracked. I want my money back."),
            new AssistantMessage("REFUND"),
            new UserMessage("Does the bedsheet set come in king size?"),
            new AssistantMessage("PRODUCT"));

    private static final Pattern LABEL =
            Pattern.compile("\\b(DELIVERY|REFUND|PRODUCT|OTHER)\\b");

    private final ChatClient chatClient;

    public IntentClassifier(ChatClient chatClient, PromptLibrary prompts) {
        this.chatClient = chatClient.mutate()
                .defaultSystem(prompts.get(PromptLibrary.CLASSIFY_INTENT))
                .defaultOptions(ChatOptions.builder().maxTokens(10))
                .build();
    }

    public Intent classify(String message) {
        String label = chatClient.prompt()
                .messages(EXAMPLES)
                .user(message)
                .call()
                .content();
        return parse(label);
    }

    /** Models add punctuation or words; take the first known label. */
    public static Intent parse(String label) {
        if (label == null) {
            return Intent.OTHER;
        }
        Matcher m = LABEL.matcher(label.toUpperCase(Locale.ROOT));
        return m.find() ? Intent.valueOf(m.group(1)) : Intent.OTHER;
    }
}
