# Chapter 18 — suggested solutions

## Exercise 1: A fallback for an empty reply

Script the misbehaviour first, with the `ScriptedChatModel` of Chapter 6:

```java
@Test
void anEmptyReplyBecomesThePoliteFallback() {
    model.script(toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
            text(""));

    AgentResponse response = agent.handle(1L, "Where is KRT-10482?");

    assertThat(response.answer()).isEqualTo(AgentService.GAVE_UP);
}
```

Then extend `AgentService.toResponse`, which already replaces Spring AI's
tool-limit message with `GAVE_UP`:

```java
if (answer == null || answer.isBlank()
        || ToolCallLimitExceededException.FINISH_REASON.equals(
                result.getMetadata().getFinishReason())) {
    log.warn("No usable answer for customer {}: {}", customerId, answer);
    answer = GAVE_UP;
}
```

A tool call written out as text (`{"name": "findOrder", ...}`) is harder to
recognise reliably. A pragmatic check: an answer that starts with `{` and
parses as JSON with a `name` field is not an answer for a customer. Test it the
same way, with a scripted reply that contains such text.

## Exercise 2: A stricter yes

Give the fact check a prompt that leaves the model no room for punctuation:

```java
Evaluator factCheck = FactCheckingEvaluator.builder(
                ChatClient.builder(recorder))
        .evaluationPrompt("""
                Document:
                {document}

                Claim:
                {claim}

                Is the claim supported by the document? Answer with one
                word, yes or no, in lower case, without punctuation.""")
        .build();
```

Keep the `{document}` and `{claim}` placeholders: the evaluator fills them.
Then compare three numbers on the same answers: the strict pass rate, the
lenient one ("starts with yes", already printed by `PolicyEvaluation`), and
the agreement with the hand labels. Expect the strict rate to move towards the
lenient one. The agreement with the hand labels changes much less, because
the fact check answers a different question ("is it supported by the
passages?") than the hand labels ("is it right?"). An answer can be fully
supported by a passage that does not answer the question.

## Exercise 3: A second judge

Build the judges from a second `ChatModel`, not from the auto-configured
builder that the assistant uses:

```java
AnthropicChatModel claude = AnthropicChatModel.builder()
        .options(AnthropicChatOptions.builder()
                .apiKey(System.getenv("ANTHROPIC_API_KEY"))
                .model("claude-haiku-5-5")
                .build())
        .build();
RubricJudge rubric = new RubricJudge(ChatClient.builder(claude));
```

The judge gets its own model; the assistant keeps running on Ollama. Run `PolicyEvaluation`
and compare the rubric judge's agreement with the hand labels for both
judges. Two things to watch: the judge's own cost (one call per answer), and
whether a stronger judge still passes wrong answers that are fluent and
confident, such as "14 days" for a lamp that has 30.

