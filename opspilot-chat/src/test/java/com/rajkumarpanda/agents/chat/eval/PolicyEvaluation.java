package com.rajkumarpanda.agents.chat.eval;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.evaluation.FactCheckingEvaluator;
import org.springframework.ai.chat.evaluation.RelevancyEvaluator;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.evaluation.Evaluator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.chat.PolicyAssistant;
import com.rajkumarpanda.agents.chat.PostgresTestContainer;
import com.rajkumarpanda.agents.knowledge.PolicyIngestion;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the golden set through the policy assistant and grades every answer
 * four ways: the code check, Spring AI's FactCheckingEvaluator and
 * RelevancyEvaluator, and a rubric judge. Compares each grader with hand
 * labels, if a labels file exists. Writes target/eval/policy-report.json.
 *
 * Run: mvn -pl opspilot-chat test -Dtest=PolicyEvaluation -Deval=true
 *      -Dsurefire.failIfNoSpecifiedTests=false
 */
@EnabledIfSystemProperty(named = "eval", matches = "true")
@SpringBootTest(properties = "spring.ai.model.chat=ollama")
@Import(PostgresTestContainer.class)
class PolicyEvaluation {

    static final JsonMapper JSON = JsonMapper.builder().build();

    /** One graded answer; a grader that failed to run leaves null. */
    record Row(String id, String question, String answer, int passages,
            boolean code, Boolean factCheck, String factReply,
            Boolean relevancy, String relevancyReply, Integer rubricScore,
            String rubricReason) {
    }

    @Autowired
    PolicyAssistant assistant;

    @Autowired
    PolicyIngestion ingestion;

    @Autowired
    ChatClient.Builder judges;

    @Autowired
    ChatModel chatModel;

    @BeforeEach
    void ingest() {
        ingestion.ingestAll();
    }

    @Test
    void gradeTheGoldenSet() throws Exception {
        GoldenSet golden = GoldenSet.load("/eval/policy-golden.json");
        // The built-in evaluators return only pass or fail; record what
        // their judge model actually replied.
        RecordingChatModel recorder = new RecordingChatModel(chatModel);
        Evaluator factCheck = FactCheckingEvaluator.builder(
                ChatClient.builder(recorder)).build();
        Evaluator relevancy = RelevancyEvaluator.builder()
                .chatClientBuilder(ChatClient.builder(recorder)).build();
        RubricJudge rubric = new RubricJudge(judges);

        List<Row> rows = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (GoldenSet.Case c : golden.cases()) {
            PolicyAssistant.Grounded grounded;
            try {
                grounded = assistant.askAsCustomerWithContext(c.question());
            } catch (RuntimeException e) {
                // A failed model call is a result too: count it, go on.
                System.out.printf("%s ERROR %s%n", c.id(), e.getMessage());
                errors.add(c.id());
                continue;
            }
            String answer = grounded.answer();
            List<Document> passages = grounded.passages();
            EvaluationResponse judged = run(() -> rubric.evaluate(
                    new EvaluationRequest(c.question(),
                            List.of(new Document(c.reference())), answer)));
            Boolean fact = pass(passages.isEmpty() ? null : run(() ->
                    factCheck.evaluate(new EvaluationRequest(passages,
                            answer))));
            String factReply = recorder.lastReply();
            Boolean relevant = pass(run(() -> relevancy.evaluate(
                    new EvaluationRequest(c.question(), passages, answer))));
            String relevancyReply = recorder.lastReply();
            Row row = new Row(c.id(), c.question(), answer, passages.size(),
                    c.passesCodeCheck(answer), fact, factReply, relevant,
                    relevancyReply,
                    judged == null ? null
                            : Math.round(judged.getScore() * 5),
                    judged == null ? null : judged.getFeedback());
            rows.add(row);
            System.out.printf("%s code=%s fact=%s rel=%s rubric=%s | %s%n"
                    + "    fact said: %s | relevancy said: %s%n",
                    row.id(), row.code(), row.factCheck(), row.relevancy(),
                    row.rubricScore(), flat(answer), shorten(factReply),
                    shorten(relevancyReply));
        }
        Path out = Path.of("target/eval/policy-report.json");
        Files.createDirectories(out.getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(out.toFile(), rows);
        System.out.printf("SUMMARY answered %d of %d, model errors %s%n",
                rows.size(), golden.cases().size(), errors);
        summarize(rows, handLabels());
    }

    /** Pass rates, and agreement with the hand labels where they exist. */
    static void summarize(List<Row> rows, Map<String, Boolean> hand) {
        Map<String, Function<Row, Boolean>> graders = new LinkedHashMap<>();
        graders.put("code check", Row::code);
        graders.put("FactCheckingEvaluator", Row::factCheck);
        graders.put("FactChecking, starts yes", r -> r.factCheck() == null
                ? null : startsYes(r.factReply()));
        graders.put("RelevancyEvaluator", Row::relevancy);
        graders.put("Relevancy, starts yes", r -> r.relevancy() == null
                ? null : startsYes(r.relevancyReply()));
        graders.put("rubric judge (>= 4)", r -> r.rubricScore() == null
                ? null : r.rubricScore() >= 4);
        graders.forEach((name, grade) -> {
            long graded = rows.stream().filter(r -> grade.apply(r) != null)
                    .count();
            long passed = rows.stream()
                    .filter(r -> Boolean.TRUE.equals(grade.apply(r)))
                    .count();
            long agree = rows.stream().filter(r -> hand.containsKey(r.id())
                    && grade.apply(r) != null
                    && grade.apply(r).equals(hand.get(r.id()))).count();
            long comparable = rows.stream().filter(r -> hand.containsKey(
                    r.id()) && grade.apply(r) != null).count();
            System.out.printf("SUMMARY %-24s pass %2d/%2d  agrees with "
                    + "hand labels %d/%d%n", name, passed, graded, agree,
                    comparable);
        });
        long handPass = hand.values().stream().filter(b -> b).count();
        System.out.printf("SUMMARY hand labels: %d of %d answers correct%n",
                handPass, hand.size());
    }

    /** eval/policy-hand-labels.json, {"P01": true, ...}, by a person. */
    static Map<String, Boolean> handLabels() throws Exception {
        try (InputStream in = PolicyEvaluation.class.getResourceAsStream(
                "/eval/policy-hand-labels.json")) {
            return in == null ? Map.of()
                    : JSON.readValue(in, new TypeReference<>() {
                    });
        }
    }

    interface Grading {
        EvaluationResponse get() throws Exception;
    }

    /** A judge is a model call too: if it fails, the run goes on. */
    static EvaluationResponse run(Grading grading) {
        try {
            return grading.get();
        } catch (Exception e) {
            System.out.println("  grader failed: " + e.getMessage());
            return null;
        }
    }

    static Boolean pass(EvaluationResponse response) {
        return response == null ? null : response.isPass();
    }

    /** A lenient reading of a yes-or-no judge: "Yes." counts as yes. */
    static boolean startsYes(String reply) {
        return reply != null && reply.strip().toLowerCase().startsWith("yes");
    }

    static String shorten(String text) {
        String flat = flat(text);
        return flat.length() <= 80 ? flat : flat.substring(0, 80) + "...";
    }

    static String flat(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ");
    }
}
