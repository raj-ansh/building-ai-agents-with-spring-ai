package com.rajkumarpanda.agents.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.knowledge.PolicyIngestion;
import com.rajkumarpanda.agents.knowledge.PolicySearchTools;
import com.rajkumarpanda.agents.memory.ConversationIds;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/**
 * Not a test: compares RAG pipelines and diagnoses each answer.
 * Run: mvn -pl opspilot-chat test -Dtest=RagExperiment -Dexperiment=true
 *      -Dsurefire.failIfNoSpecifiedTests=false
 */
@EnabledIfSystemProperty(named = "experiment", matches = "true")
@SpringBootTest(properties = "spring.ai.model.chat=ollama")
@Import(PostgresTestContainer.class)
class RagExperiment {

    @Autowired
    PolicyAssistant assistant;

    @Autowired
    PolicyRag rag;

    @Autowired
    PolicyIngestion ingestion;

    @Autowired
    ConversationService conversations;

    @BeforeEach
    void ingest() {
        ingestion.ingestAll();
    }

    /** Where a wrong answer went wrong. */
    static String diagnose(boolean retrieved, boolean correct) {
        if (correct) {
            return retrieved ? "OK" : "OK without the passage";
        }
        return retrieved ? "GENERATION failure" : "RETRIEVAL failure";
    }

    @Test
    void comparePipelines() {
        Map<String, PolicyRag.Steps> variants = new java.util.LinkedHashMap<>();
        variants.put("plain", PolicyRag.Steps.NONE);
        variants.put("rewrite", new PolicyRag.Steps(true, false, false));
        variants.put("multi-query", new PolicyRag.Steps(false, true, false));
        variants.put("rerank", new PolicyRag.Steps(false, false, true));
        List<PolicyEval> cases = new ArrayList<>(PolicyEval.PLAIN);
        cases.addAll(PolicyEval.COLLOQUIAL);

        for (var variant : variants.entrySet()) {
            RetrievalAugmentationAdvisor advisor =
                    rag.forCustomers(variant.getValue());
            Map<String, Integer> diagnosis = new TreeMap<>();
            int retrievedPlain = 0;
            int retrievedColloquial = 0;
            int cleanCitations = 0;
            long millis = 0;
            long inputTokens = 0;
            for (PolicyEval eval : cases) {
                long start = System.currentTimeMillis();
                ChatResponse response = assistant.respond(eval.question(),
                        advisor);
                millis += System.currentTimeMillis() - start;
                inputTokens += response.getMetadata().getUsage()
                        .getPromptTokens();
                List<Document> passages = response.getMetadata()
                        .getOrDefault(RetrievalAugmentationAdvisor
                                .DOCUMENT_CONTEXT, List.of());
                String answer = response.getResult().getOutput().getText();
                boolean retrieved = eval.refusal() || passages.stream()
                        .anyMatch(d -> eval.retrievedBy(
                                (String) d.getMetadata().get("source"),
                                d.getText()));
                boolean correct = eval.answeredBy(answer);
                PolicyAnswer checked = CitationCheck.check(answer, passages);
                cleanCitations += checked.problems().isEmpty() ? 1 : 0;
                if (retrieved && !eval.refusal()) {
                    if (PolicyEval.PLAIN.contains(eval)) {
                        retrievedPlain++;
                    } else {
                        retrievedColloquial++;
                    }
                }
                String verdict = eval.refusal()
                        ? (correct ? "OK (refused)" : "LEAKED")
                        : diagnose(retrieved, correct);
                diagnosis.merge(verdict, 1, Integer::sum);
                System.out.printf("EXPERIMENT %s | %s | %s | %s :: %s%n",
                        variant.getKey(), verdict, checked.problems(),
                        eval.question(), answer.replace('\n', ' '));
            }
            System.out.printf("EXPERIMENT SUMMARY %s: retrieved %d/12 plain, "
                    + "%d/10 colloquial; %s; clean citations %d/%d; "
                    + "%d s and %d input tokens per question%n",
                    variant.getKey(), retrievedPlain, retrievedColloquial,
                    diagnosis, cleanCitations, cases.size(),
                    millis / 1000 / cases.size(),
                    inputTokens / cases.size());
        }
    }

    @Test
    void doesTheAgentChooseToSearch() {
        Logger toolLog = (Logger) LoggerFactory
                .getLogger(PolicySearchTools.class);
        ListAppender<ILoggingEvent> searches = new ListAppender<>();
        searches.start();
        toolLog.addAppender(searches);
        List<String> questions = List.of(
                "How many days do I have to return a table lamp?",
                "Does the warranty cover water damage?",
                "Is delivery free for a 500 rupee order?",
                "Where is my order KRT-20931?",
                "What did I buy in order KRT-10482?",
                "I bought a lamp in order KRT-10482. Can I still return it?");
        for (int run = 1; run <= 2; run++) {
            for (String question : questions) {
                searches.list.clear();
                AgentResponse response = conversations.send(1L,
                        ConversationIds.newConversation(), question);
                System.out.printf("EXPERIMENT agent run %d | searched %s | "
                        + "%s :: %s%n", run,
                        searches.list.stream()
                                .map(ILoggingEvent::getFormattedMessage)
                                .toList(),
                        question, response.answer().replace('\n', ' '));
            }
        }
    }
}
