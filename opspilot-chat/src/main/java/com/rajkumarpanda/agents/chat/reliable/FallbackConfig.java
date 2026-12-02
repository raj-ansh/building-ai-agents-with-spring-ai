package com.rajkumarpanda.agents.chat.reliable;

import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.retry.RetryTemplate;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;

/**
 * Claude first, a second model when Claude fails. Every ChatClient built
 * from Spring AI's ChatClient.Builder gets the @Primary model.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("opspilot.fallback.enabled")
class FallbackConfig {

    /** The fallback. Spring AI creates no Ollama chat model for us here. */
    @Bean
    @ConditionalOnMissingBean(name = "fallbackModel")
    ChatModel fallbackModel(OllamaApi ollama, RetryTemplate retry,
            ObservationRegistry observations,
            @Value("${opspilot.fallback.model}") String model) {
        return OllamaChatModel.builder()
                .ollamaApi(ollama)
                .options(OllamaChatOptions.builder().model(model).build())
                .retryTemplate(retry)
                .observationRegistry(observations)
                .build();
    }

    @Bean
    @Primary
    FallbackChatModel chatModel(AnthropicChatModel claude,
            @Qualifier("fallbackModel") ChatModel fallback,
            MeterRegistry meters) {
        return new FallbackChatModel(claude, fallback, meters);
    }
}
