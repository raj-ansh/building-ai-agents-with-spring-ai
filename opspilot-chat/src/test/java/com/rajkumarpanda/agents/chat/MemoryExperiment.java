package com.rajkumarpanda.agents.chat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.rajkumarpanda.agents.memory.ConversationIds;
import com.rajkumarpanda.agents.memory.CustomerPreferences;

/**
 * Not a test: prints input tokens per turn, and whether a fact from the
 * first turn survives to the last turn, on a real model.
 * Run: mvn -pl opspilot-chat test -Dtest=MemoryExperiment -Dexperiment=true
 *      -Dsurefire.failIfNoSpecifiedTests=false
 *      -Dopspilot.memory.store=session -Dopspilot.memory.max-messages=6
 */
@EnabledIfSystemProperty(named = "experiment", matches = "true")
@SpringBootTest(properties = "spring.ai.model.chat=ollama")
@Import(PostgresTestContainer.class)
class MemoryExperiment {

    static final int RUNS = 3;

    static final List<String> TURNS = List.of(
            "I am moving house on 20 November. "
                    + "What did I buy in order KRT-10482?",
            "Has order KRT-20931 shipped?",
            "What are your support hours?",
            "Please list all my orders.",
            "What did I buy in order KRT-20931?",
            "Was order KRT-10482 delivered?",
            "Do you work on Saturdays?",
            "On which date did I say I am moving house?");

    @Autowired
    ConversationService conversations;

    @Autowired
    CustomerPreferences preferences;

    @Autowired
    JdbcClient jdbc;

    @Test
    void measure() {
        for (int run = 1; run <= RUNS; run++) {
            // Runs must not share what an earlier run saved.
            jdbc.sql("DELETE FROM customer_preference").update();
            String id = ConversationIds.newConversation();
            for (int turn = 0; turn < TURNS.size(); turn++) {
                AgentResponse response =
                        conversations.send(1L, id, TURNS.get(turn));
                System.out.printf("EXPERIMENT run %d turn %d: input %d, "
                        + "output %d :: %s%n", run, turn + 1,
                        response.inputTokens(), response.outputTokens(),
                        response.answer().replace((char) 10, (char) 32));
            }
            System.out.printf("EXPERIMENT run %d preferences: %s%n", run,
                    preferences.of(1L));
        }
    }
}
