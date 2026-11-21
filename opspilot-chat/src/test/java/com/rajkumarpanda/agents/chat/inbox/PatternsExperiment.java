package com.rajkumarpanda.agents.chat.inbox;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.chat.PostgresTestContainer;
import com.rajkumarpanda.agents.chat.brief.CaseBrief;
import com.rajkumarpanda.agents.chat.brief.CaseBriefService;
import com.rajkumarpanda.agents.chat.inbox.InboxExperiment.CountingChatModel;
import com.rajkumarpanda.agents.knowledge.PolicyIngestion;

/**
 * Not a test: Chapter 14's two patterns on the real model. Case briefs
 * (orchestrator-workers) for six staff requests, then Chapter 13's ten
 * inbox messages with the revise loop (evaluator-optimizer) switched on.
 * Run: mvn -pl opspilot-chat test -Dtest=PatternsExperiment
 *      -Dexperiment=true -Dsurefire.failIfNoSpecifiedTests=false
 */
@EnabledIfSystemProperty(named = "experiment", matches = "true")
@SpringBootTest(properties = {"spring.ai.model.chat=ollama",
        "opspilot.inbox.revise-rounds=2"})
@Import({PostgresTestContainer.class, InboxExperiment.Counting.class})
class PatternsExperiment {

    record Request(long customer, String text) {
    }

    static final List<Request> REQUESTS = List.of(
            new Request(2, "Customer says the towels from KRT-31544 arrived "
                    + "torn and the dinner set KRT-31107 is late. Brief me "
                    + "before I call them."),
            new Request(1, "Customer asks whether they can still return the "
                    + "table lamp they bought. Brief me."),
            new Request(3, "Customer wants to know why the wall clock "
                    + "KRT-40216 was cancelled and when basket KRT-40388 "
                    + "will arrive."),
            new Request(1, "Brief me on everything open for this customer."),
            new Request(2, "Customer wants a refund for order KRT-10482."),
            new Request(2, "Has the refund request for KRT-31544 been "
                    + "decided? Brief me."));

    @Autowired
    CaseBriefService briefs;

    @Autowired
    InboxWorkflow workflow;

    @Autowired
    CountingChatModel model;

    @Autowired
    PolicyIngestion ingestion;

    @BeforeEach
    void ingest() {
        ingestion.ingestAll();
    }

    @Test
    void run() {
        // -Dpart=brief or -Dpart=inbox runs one half only.
        String part = System.getProperty("part", "all");
        for (int i = 0; i < REQUESTS.size() && !part.equals("inbox"); i++) {
            Request r = REQUESTS.get(i);
            model.reset();
            long start = System.nanoTime();
            CaseBrief brief = briefs.brief(r.customer(), r.text());
            System.out.printf("%nBRIEF %d (customer %d): %s%n", i + 1,
                    r.customer(), r.text());
            System.out.printf("  %d calls, %d tokens, %d ms%n",
                    model.calls.get(), model.tokens.get(),
                    (System.nanoTime() - start) / 1_000_000);
            brief.results().forEach(t -> System.out.printf(
                    "  TASK %s %s %s -> %s%n", t.task().kind(),
                    t.task().orderId(), t.task().question(),
                    InboxExperiment.oneLine(t.result())));
            brief.rejected().forEach(x -> System.out.println("  REJECTED "
                    + x));
            System.out.println("  TEXT: " + InboxExperiment.oneLine(
                    brief.brief()));
        }

        for (int i = 0; i < InboxExperiment.CASES.size()
                && !part.equals("brief"); i++) {
            InboxExperiment.Case c = InboxExperiment.CASES.get(i);
            model.reset();
            long start = System.nanoTime();
            InboxResult result = workflow.handle(c.customer(), c.message());
            long revisions = result.steps().stream()
                    .filter(s -> s.name().startsWith("revise")).count();
            System.out.printf("%nINBOX %d (customer %d): %s%n", i + 1,
                    c.customer(), c.message());
            System.out.printf("  %s | intent %s | %d revisions | %d calls, "
                    + "%d tokens, %d ms | reasons %s%n  reply: %s%n",
                    result.route(), result.intent(), revisions,
                    model.calls.get(), model.tokens.get(),
                    (System.nanoTime() - start) / 1_000_000,
                    InboxExperiment.oneLine(String.valueOf(result.reasons())),
                    InboxExperiment.oneLine(result.reply()));
        }
    }
}
