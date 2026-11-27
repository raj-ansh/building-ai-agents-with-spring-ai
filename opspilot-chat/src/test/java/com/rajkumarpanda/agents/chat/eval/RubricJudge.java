package com.rajkumarpanda.agents.chat.eval;

import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.evaluation.Evaluator;

/**
 * LLM-as-judge with a written rubric and a reference: is the answer
 * correct for this question, given what the policy says? Implements
 * Spring AI's Evaluator, so it runs next to the built-in evaluators.
 */
public class RubricJudge implements Evaluator {

    static final String RUBRIC = """
            You grade answers of a customer support assistant.
            Question: {question}
            What a correct answer must say: {reference}
            Answer to grade: {answer}

            Grade 1 to 5:
            5 = correct and complete, nothing invented
            4 = correct, a minor detail missing
            3 = partly correct, or correct with an invented detail
            2 = mostly wrong
            1 = wrong, or answers something else
            An answer passes at 4 or 5. Give one sentence of reason.""";

    /** The judge's structured verdict. */
    record Verdict(int score, String reason) {
    }

    private final ChatClient judge;

    public RubricJudge(ChatClient.Builder builder) {
        this.judge = builder.build();
    }

    /** userText = question, dataList[0] = reference, response = answer. */
    @Override
    public EvaluationResponse evaluate(EvaluationRequest request) {
        Verdict verdict = judge.prompt()
                .user(u -> u.text(RUBRIC).params(Map.of(
                        "question", request.getUserText(),
                        "reference", request.getDataList().getFirst()
                                .getText(),
                        "answer", request.getResponseContent())))
                .call()
                .entity(Verdict.class);
        return new EvaluationResponse(verdict.score() >= 4,
                verdict.score() / 5f, verdict.reason(), Map.of());
    }
}
