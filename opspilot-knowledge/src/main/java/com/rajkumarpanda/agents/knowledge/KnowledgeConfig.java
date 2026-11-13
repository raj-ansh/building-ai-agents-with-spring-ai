package com.rajkumarpanda.agents.knowledge;

import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class KnowledgeConfig {

    /**
     * Spring AI splits at 800 tokens by default. Smaller chunks send
     * less text to the model, and stay inside the embedding model's
     * 512-token window.
     */
    @Bean
    TextSplitter policySplitter(
            @Value("${opspilot.knowledge.chunk-size:300}") int chunkSize) {
        return TokenTextSplitter.builder()
                .withChunkSize(chunkSize)
                .build();
    }
}
