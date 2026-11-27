package com.rajkumarpanda.agents.chat.eval;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import tools.jackson.core.type.TypeReference;

/**
 * Grades the last report again against the hand labels, without a model:
 * label the answers once, then compare every grader in a second.
 *
 * Run: mvn -pl opspilot-chat test -Dtest=PolicyReportRegrade
 *      -Deval=true -Dsurefire.failIfNoSpecifiedTests=false
 */
@EnabledIfSystemProperty(named = "eval", matches = "true")
class PolicyReportRegrade {

    @Test
    void compareTheGradersWithTheHandLabels() throws Exception {
        List<PolicyEvaluation.Row> rows = PolicyEvaluation.JSON.readValue(
                Path.of("target/eval/policy-report.json").toFile(),
                new TypeReference<>() {
                });
        PolicyEvaluation.summarize(rows, PolicyEvaluation.handLabels());
    }
}
