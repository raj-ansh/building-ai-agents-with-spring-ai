# Chapter 2 — suggested solutions

All changes are in `opspilot-raw-loop`. They are shown here, not applied to the
module, so the module stays identical to the book's listings.

## Exercise 1: Add a `listOrders` tool

Add to `KartlyTools`:

```java
static Tool listOrders() {
    return new Tool(
            "listOrders",
            "List the IDs of all orders of the signed-in customer. "
                    + "Use findOrder for the details of one order.",
            JSON.readTree("""
                    {"type": "object", "properties": {}}
                    """),
            input -> String.join(", ", ORDERS.keySet()));
}
```

and register it in `all()`:

```java
public static List<Tool> all() {
    return List.of(findOrder(), getShippingStatus(), listOrders());
}
```

What to look for in the trace: a capable model calls `listOrders` once, then
`findOrder` for each ID (often both `findOrder` calls in the same step, as two
`tool_use` blocks). Small local models sometimes stop after `listOrders` and
answer with IDs only. That is a model-quality difference, not a bug in the loop.

Note the description points to `findOrder`. Telling the model how tools relate
to each other is one of the cheapest ways to improve tool choice (Chapter 6).

Also note that a real `listOrders` must take the customer from your security
context, never from a model argument. Chapter 6 shows how with `ToolContext`.

## Exercise 2: Compare costs

```bash
export OPSPILOT_PROVIDER=anthropic
ANTHROPIC_MODEL=claude-sonnet-5-5 mvn -q -pl opspilot-raw-loop exec:java
ANTHROPIC_MODEL=claude-haiku-5-5  mvn -q -pl opspilot-raw-loop exec:java
```

`RawLoopApp` prints an estimated cost using Sonnet 5.5 prices. For Haiku 5.5,
recompute by hand from the printed token counts:

```text
cost = input_tokens / 1,000,000 x 0.10 + output_tokens / 1,000,000 x 0.50
```

A good answer reports both token counts, both costs, and a judgement of whether
the Haiku answer was correct and complete for this question. Price alone is not
the decision.

## Exercise 3: Retry 429 and 5xx

Replace `send` in `MessagesClient` with a version that retries:

```java
private static final int MAX_ATTEMPTS = 4; // 1 try + 3 retries

public JsonNode send(JsonNode requestBody) {
    String body = json.writeValueAsString(requestBody);
    for (int attempt = 1; ; attempt++) {
        HttpResponse<String> response = sendOrFail(build(body));
        int status = response.statusCode();
        if (status == 200) {
            return json.readTree(response.body());
        }
        boolean retryable = status == 429 || status >= 500;
        if (!retryable || attempt == MAX_ATTEMPTS) {
            throw new ModelApiException(status, response.body());
        }
        sleep(Duration.ofSeconds(1L << (attempt - 1))); // 1, 2, 4 s
    }
}
```

`build(body)` is the `HttpRequest` builder code from Listing 2.2, moved into its
own method. `sleep` wraps `Thread.sleep` and restores the interrupt flag on
`InterruptedException`.

To test it, give `FakeMessagesServer` a way to return a status code, queue a
`529` reply followed by a normal reply, and assert that the loop returns the
normal answer and that the server saw two requests. Use a shorter delay in tests
(for example, make the base delay a constructor argument).

Production retries should also respect a `retry-after` response header when the
API sends one, and add random jitter so many clients do not retry at the same
moment. Chapter 21 covers this with Spring's retry support.
