package com.rajkumarpanda.agents.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PromptProperties.class)
class ChatConfig {

    @Bean
    ChatClient chatClient(ChatClient.Builder builder, PromptLibrary prompts) {
        return builder
                .defaultSystem(prompts.get(PromptLibrary.CUSTOMER_SYSTEM))
                .defaultOptions(ChatOptions.builder().maxTokens(1024))
                .build();
    }
}
