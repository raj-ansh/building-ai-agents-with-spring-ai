package com.rajkumarpanda.agents.chat.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.chat.PolicyAssistant;
import com.rajkumarpanda.agents.chat.PostgresTestContainer;
import com.rajkumarpanda.agents.knowledge.PolicyIngestion;

import tools.jackson.databind.json.JsonMapper;

/**
 * The regression gate for CI: the golden set on a real model, with only
 * Docker needed, graded by the code check alone so that the verdict does
 * not depend on a second model. Fails when the pass rate falls below the
 * baseline minus its tolerance.
 *
 * Run: mvn -pl opspilot-chat -am verify -Deval=true
 *      -Dit.test=PolicyQualityGateIT -Dtest=NoSuchTest
 *      -Dsurefire.failIfNoSpecifiedTests=false
 */
@EnabledIfSystemProperty(named = "eval", matches = "true")
@SpringBootTest(properties = "spring.ai.model.chat=ollama")
@Import({PostgresTestContainer.class, OllamaTestContainer.class})
class PolicyQualityGateIT {

    /** The committed baseline: a measured pass rate and the allowed drop. */
    record Baseline(double codeCheckPassRate, double tolerance,
            String measured) {
    }

    @Autowired
    PolicyAssistant assistant;

    @Autowired
    PolicyIngestion ingestion;

    @BeforeEach
    void ingest() {
        ingestion.ingestAll();
    }

    @Test
    void theGoldenSetStaysAboveTheBaseline() {
        GoldenSet golden = GoldenSet.load("/eval/policy-golden.json");
        Baseline baseline = baseline("/eval/policy-baseline.json");

        List<String> failed = golden.cases().stream()
                .filter(c -> !c.passesCodeCheck(
                        assistant.askAsCustomer(c.question()).answer()))
                .map(GoldenSet.Case::id)
                .toList();
        double rate = 1.0 - (double) failed.size() / golden.cases().size();

        System.out.printf("GATE pass rate %.2f (baseline %.2f - %.2f), "
                + "failed: %s%n", rate, baseline.codeCheckPassRate(),
                baseline.tolerance(), failed);
        assertThat(rate).as("pass rate on %s; failed cases %s",
                golden.name(), failed).isGreaterThanOrEqualTo(
                baseline.codeCheckPassRate() - baseline.tolerance());
    }

    static Baseline baseline(String resource) {
        try (InputStream in = PolicyQualityGateIT.class
                .getResourceAsStream(resource)) {
            return JsonMapper.builder().build().readValue(in,
                    Baseline.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
