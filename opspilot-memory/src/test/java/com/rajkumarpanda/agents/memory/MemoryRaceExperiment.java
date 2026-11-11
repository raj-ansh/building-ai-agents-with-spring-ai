package com.rajkumarpanda.agents.memory;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Not a test: two requests write to one conversation at the same time.
 * Run: mvn -pl opspilot-memory -am test -Dtest=MemoryRaceExperiment
 *      -Dexperiment=true -Dsurefire.failIfNoSpecifiedTests=false
 */
@EnabledIfSystemProperty(named = "experiment", matches = "true")
@SpringBootTest(properties = {
        "spring.ai.chat.memory.repository.jdbc.initialize-schema=never",
        "spring.ai.session.repository.jdbc.initialize-schema=never",
        "opspilot.memory.max-messages=1000" })
@Import(PostgresTestContainer.class)
class MemoryRaceExperiment {

    static final int WRITES_PER_THREAD = 20;

    @Autowired
    ChatMemory memory;

    @Autowired
    ChatMemoryRepository repository;

    @Test
    void writeFromTwoThreads() throws Exception {
        ChatMemory unlocked = MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository).maxMessages(1000).build();
        measure("without lock", unlocked);
        measure("with lock", memory);
    }

    private void measure(String label, ChatMemory memory) throws Exception {
        for (int run = 0; run <= 3; run++) {
            // Run 0 is the baseline: one thread, so no race.
            List<String> threads =
                    run == 0 ? List.of("a") : List.of("a", "b");
            String id = ConversationIds.memoryId(1L,
                    ConversationIds.newConversation());
            int errors = 0;
            try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
                List<Future<Integer>> results = new ArrayList<>();
                for (String thread : threads) {
                    results.add(pool.submit(
                            () -> write(memory, id, thread)));
                }
                for (Future<Integer> result : results) {
                    errors += result.get();
                }
            }
            List<String> texts = memory.get(id).stream()
                    .map(m -> m.getText()).toList();
            int written = threads.size() * WRITES_PER_THREAD;
            System.out.printf("EXPERIMENT %s, run %d: wrote %d, stored %d, "
                    + "distinct %d, errors %d%n", label, run, written,
                    texts.size(), texts.stream().distinct().count(), errors);
        }
    }

    private int write(ChatMemory memory, String id, String thread) {
        int errors = 0;
        for (int i = 0; i < WRITES_PER_THREAD; i++) {
            try {
                memory.add(id, new UserMessage(thread + i));
            } catch (RuntimeException e) {
                errors++;
            }
        }
        return errors;
    }
}
