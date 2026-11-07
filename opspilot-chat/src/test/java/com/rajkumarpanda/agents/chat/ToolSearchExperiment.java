package com.rajkumarpanda.agents.chat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.tool.toolsearch.index.lucene.LuceneToolIndex;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * Not a test: compares input tokens on a real model, with all 30 tools
 * sent up front and with tool search.
 * Run: mvn -pl opspilot-chat test -Dtest=ToolSearchExperiment
 *      -Dexperiment=true -Dsurefire.failIfNoSpecifiedTests=false
 */
@EnabledIfSystemProperty(named = "experiment", matches = "true")
@SpringBootTest(properties = "spring.ai.model.chat=ollama")
@Import(PostgresTestContainer.class)
class ToolSearchExperiment {

    static final int RUNS = 5;

    static final String QUESTION = "How many loyalty points do I have?";

    @Autowired
    ChatModel chatModel;

    @Test
    void compareInputTokens() {
        for (int run = 1; run <= RUNS; run++) {
            ChatClient allTools = ChatClient.builder(chatModel)
                    .defaultTools(ToolCatalog.tools().toArray())
                    .build();
            report("all 30 tools", allTools.prompt(QUESTION)
                    .call().chatResponse());

            String session = "exp-" + run;
            ChatClient search = ChatClient.builder(chatModel)
                    .defaultAdvisors(ToolSearchToolCallingAdvisor.builder()
                            .toolIndex(new SafeToolIndex(
                                    new LuceneToolIndex(), 3))
                            .maxResults(3)
                            .build())
                    .defaultTools(ToolCatalog.tools().toArray())
                    .build();
            try {
                report("tool search", search.prompt(QUESTION)
                        .advisors(a -> a.param(
                                ChatMemory.CONVERSATION_ID, session))
                        .call().chatResponse());
            } catch (RuntimeException e) {
                System.out.println("EXPERIMENT tool search: FAILED :: "
                        + e.getMessage());
            }
        }
    }

    private static void report(String label, ChatResponse response) {
        var usage = response.getMetadata().getUsage();
        String answer = response.getResult().getOutput().getText();
        System.out.printf(
                "EXPERIMENT %s: input %d, output %d, correct %s :: %s%n",
                label, usage.getPromptTokens(), usage.getCompletionTokens(),
                answer.contains("120"), answer.replace((char) 10, (char) 32));
    }
}
