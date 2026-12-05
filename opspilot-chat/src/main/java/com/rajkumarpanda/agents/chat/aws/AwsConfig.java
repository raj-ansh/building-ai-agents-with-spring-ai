package com.rajkumarpanda.agents.chat.aws;

import org.springframework.ai.bedrock.converse.BedrockChatOptions;
import org.springframework.ai.bedrock.converse.BedrockProxyChatModel;
import org.springframework.ai.bedrock.converse.api.BedrockCacheOptions;
import org.springframework.ai.bedrock.converse.api.BedrockCacheStrategy;
import org.springframework.ai.model.bedrock.autoconfigure.BedrockAwsConnectionProperties;
import org.springframework.ai.model.bedrock.converse.autoconfigure.BedrockConverseProxyChatProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import io.micrometer.observation.ObservationRegistry;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.regions.providers.AwsRegionProvider;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;

/**
 * Chapter 22: Spring AI's Bedrock chat model, built as its
 * auto-configuration does, plus one option that has no property: the
 * cache point goes before the last system block, the customer's notes.
 * Without it, every customer gets a cache of their own (Chapter 20).
 */
@Configuration(proxyBeanMethods = false)
@Profile("aws")
class AwsConfig {

    @Bean
    BedrockProxyChatModel bedrockChatModel(
            AwsCredentialsProvider credentials, AwsRegionProvider region,
            BedrockAwsConnectionProperties connection,
            BedrockConverseProxyChatProperties chat,
            ObjectProvider<ObservationRegistry> observations,
            ObjectProvider<BedrockRuntimeClient> client) {
        BedrockChatOptions options = chat.toOptions().mutate()
                .cacheOptions(BedrockCacheOptions.builder()
                        .strategy(BedrockCacheStrategy.SYSTEM_AND_TOOLS)
                        .multiBlockSystemCaching(true)
                        .build())
                .build();
        return BedrockProxyChatModel.builder()
                .credentialsProvider(credentials)
                .region(region.getRegion())
                .timeout(connection.getTimeout())
                .options(options)
                .observationRegistry(observations
                        .getIfUnique(() -> ObservationRegistry.NOOP))
                .bedrockRuntimeClient(client.getIfAvailable())
                .build();
    }
}
