package com.rajkumarpanda.agents.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class ChatConfig {

    static final String SYSTEM_PROMPT = """
            You are OpsPilot, the support assistant of Kartly, an online
            home-goods shop. Be friendly and brief: two or three sentences.
            Use only the order facts you are given. If you do not have the
            facts you need, say so and ask for the order ID.
            """;

    @Bean
    ChatClient chatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultOptions(ChatOptions.builder().maxTokens(1024))
                .build();
    }
}
