package com.rajkumarpanda.agents.memory;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;
import org.springframework.ai.session.compaction.RecursiveSummarizationCompactionStrategy;
import org.springframework.ai.session.compaction.TurnCountTrigger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class MemoryConfig {

    @Bean
    ChatMemory chatMemory(ChatMemoryRepository repository, JdbcClient jdbc,
            PlatformTransactionManager transactionManager,
            @Value("${opspilot.memory.max-messages:20}") int maxMessages) {
        ChatMemory window = MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository)
                .maxMessages(maxMessages)
                .build();
        return new LockingChatMemory(window, jdbc, transactionManager);
    }

    @Bean
    @ConditionalOnProperty(name = "opspilot.memory.store",
            havingValue = "jdbc", matchIfMissing = true)
    Advisor jdbcMemory(ChatMemory chatMemory) {
        return MessageChatMemoryAdvisor.builder(chatMemory).build();
    }

    /** Community, not core: keeps tool calls and summarises old turns. */
    @Bean
    @ConditionalOnProperty(name = "opspilot.memory.store",
            havingValue = "session")
    Advisor sessionMemory(SessionService sessions, ChatModel chatModel,
            @Value("${opspilot.memory.compact-after-turns:10}") int turns,
            @Value("${opspilot.memory.keep-events:6}") int keepEvents) {
        ChatClient summarizer = ChatClient.create(chatModel);
        return SessionMemoryAdvisor.builder(sessions)
                .compactionTrigger(new TurnCountTrigger(turns))
                .compactionStrategy(RecursiveSummarizationCompactionStrategy
                        .builder(summarizer)
                        .maxEventsToKeep(keepEvents)
                        .build())
                .build();
    }
}
