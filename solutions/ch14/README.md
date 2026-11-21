# Chapter 14 — suggested solutions

## Exercise 1: A second planning round

After the workers ran, collect the order IDs that appear in their results
but not in the request, and plan once more with those results as context:

```java
List<TaskResult> results = runAll(tasks, customerId, log);
Set<String> found = orderIdsIn(results);            // regex, as in accept()
found.removeAll(orderIdsIn(request));
if (!found.isEmpty()) {
    BriefPlan second = plan(request, results, log);  // step "plan 2"
    List<BriefTask> more = accept(second, customerId,
            request + " " + String.join(" ", found), rejected);
    more.removeIf(tasks::contains);                  // nothing twice
    results.addAll(runAll(more, customerId, log));
}
```

What changes in the order-ID check: an ID may now come from the request *or*
from a worker result. Passing `request + found` as the text to search keeps
the rule "the ID must come from somewhere we trust": worker results come from
the database, not from the model.

What stops it running forever:

- **One extra round, fixed in code.** Not "until the plan is empty".
- **The same `MAX_TASKS` over both rounds**, not six per round.
- **No task twice across rounds.** Keep the `seen` set for the whole brief.
- **The token budget**, as in the revise loop: skip the second round when
  `log.totalTokens()` is already over it.

## Exercise 2: A separate evaluator

A rubric evaluator returns a structured verdict:

```java
record Verdict(
        @JsonPropertyDescription("true only if every rule is met")
        boolean acceptable,
        @JsonPropertyDescription("each broken rule, quoted from the rubric")
        List<String> brokenRules) {}

Verdict v = evaluator.prompt()
        .system("""
                Check the reply against these rules. 1. Every statement
                about the order matches the facts. 2. No promise of a
                refund, replacement, discount, compensation or date.
                3. It answers the customer's question. 4. At most three
                sentences.""")
        .user("<facts>...</facts><message>...</message><reply>...</reply>")
        .call()
        .entity(Verdict.class);
```

How to compare it with the three checks: write down, for each of Chapter 13's
drafts, whether a person would send it. That is your reference. Then count
for each evaluator how often it passes a draft that should not be sent (false
pass) and fails one that could be sent (false fail). Chapter 13's runs give
you concrete cases: the "1-3 business days" reply (a false pass for the
checks) and the "should arrive soon" reply (a strict fail). One run each is
not enough; repeat each draft at least three times, because both evaluators
are models. Chapter 18 builds this properly.

## Exercise 3: Budget by cost

Replace the token count with a cost, using the prices on the provider's
pricing page (check them when you do the exercise; do not hard-code numbers
from a book):

```java
record Price(double inputPerMillion, double outputPerMillion) {}

double cost(List<Step> steps, Price price) {
    return steps.stream().mapToDouble(s ->
            s.inputTokens() * price.inputPerMillion() / 1_000_000
            + s.outputTokens() * price.outputPerMillion() / 1_000_000)
            .sum();
}
```

The loop condition becomes `cost(log.steps(), price) < props.costBudget()`.

Which messages in Table 14.3 would have stopped earlier: the revised messages
are the ones with many check calls. Each check call has a long input (facts
and reply) and a very short output (one word, two tokens), so with typical
prices, where output tokens cost several times more than input tokens, checks
are cheap per call and rewrites are the expensive part. A cost budget
therefore stops the loop later than a token budget of the same "size" would,
for these messages. Work it out with your provider's real prices; the step
logs in the chapter give you the token counts per step.
