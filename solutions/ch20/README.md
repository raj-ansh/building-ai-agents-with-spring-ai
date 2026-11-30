# Chapter 20 — suggested solutions

## Exercise 1: Finish the turn

Split the advisor in two. A gate at `HIGHEST_PRECEDENCE + 290` runs once per
message, just outside the tool loop, and refuses a new turn:

```java
@Override
public ChatClientResponse adviseCall(ChatClientRequest request,
        CallAdvisorChain chain) {
    Long customer = BudgetAdvisor.customer(request);
    return customer != null && budget.isSpent(customer)
            ? BudgetAdvisor.refusal(request, customer)
            : chain.nextCall(request);
}
```

`BudgetAdvisor` stays inside the loop, because that is where each call's usage
is visible, but it only counts: remove the `isSpent` check from both methods
and make `customer` and `refusal` package-visible. Do the same for the stream.

`BudgetTest.aTurnIsStoppedBetweenTwoSteps` now fails, as it should: the turn
finishes. Change it to expect the answer and 640 tokens used (200 + 2 x 220).

How far can one turn go over? Chapter 6 limits a turn to ten tool calls in
total, so if each step asks for one tool, the loop makes at most eleven model
calls. Each one resends the whole conversation, so the last calls are the
largest. Eleven calls of about 1,500 tokens are 16,500 tokens. Measure your own
largest turn, and lower `max-total-tool-calls` if it is too much.

## Exercise 2: A budget in dollars

Store whole micro-dollars (millionths) in the `BIGINT` column; adding up
floating-point dollars in SQL collects rounding errors. Round each call up:

```java
static final long UNKNOWN_PER_TOKEN = 10;

static long of(ModelPrices prices, String model, Usage usage) {
    return prices.cost(model, usage)
            .map(usd -> usd.movePointRight(6)
                    .setScale(0, RoundingMode.CEILING).longValueExact())
            // Unknown price: charge as if every token were output.
            .orElse(UNKNOWN_PER_TOKEN * usage.getTotalTokens());
}
```

A call with an unknown price must not be free, or the budget has a hole for
every new model. Charging a deliberately high price (here $10 per million, the
output price of Sonnet 5.5) keeps the limit working, and the unpriced-calls
counter tells you to fix the list. On Ollama that means every call is charged
the high price; give local models a price of 0 in the list if you do not want
that.

Dollars are fairer than tokens when features use different models, and cached
tokens finally count for what they cost. Tokens are easier to explain to a
customer and do not change when a price list does.

## Exercise 3: Break the cache

Put the time in front of the system prompt in `ConversationService.send`:

```java
.system("Now: " + Instant.now() + "\n" + systemPrompt)
```

Two tests fail: `theCachedPartIsTheSameForEveryCustomer` and
`aCustomerWithoutNotesGetsTheSameCachedBlock`. Both compare the first system
block of two requests, and it now differs on every request. The tools come
before the system prompt, so their own breakpoint still works.

In production nothing fails. The answers stay correct and the latency barely
moves. What changes is money: every call writes the system prompt to the cache,
at 1.25 times the input price, and none reads it. You would see it in
`gen_ai.usage.cache_read.input_tokens` on the spans, and in a cost per turn that
rose on the day of the release. If the agent needs the time, put it into the
second system message, after the cached part, or offer a tool that returns it.
