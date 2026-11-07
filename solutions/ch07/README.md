# Chapter 7 — suggested solutions

## Exercise 1: Cancel an order

Follow the refund pattern: a service that owns the rules, a tool that only
asks, and a place in `NEEDS_CONFIRMATION`.

Add `CANCELLATION_REQUESTED` to `OrderStatus`, then in a `CancellationService`:

```java
Order order = orders.findByIdAndCustomerId(id, customerId).orElse(null);
if (order == null) {
    return new CancellationRequest(Outcome.NOT_ELIGIBLE, "No such order");
}
if (order.getStatus() == OrderStatus.CANCELLATION_REQUESTED) {
    return new CancellationRequest(Outcome.ALREADY_OPEN, "Already requested");
}
if (order.getStatus() != OrderStatus.PAID) {
    return new CancellationRequest(Outcome.NOT_ELIGIBLE,
            "Only unshipped orders can be cancelled");
}
order.requestCancellation();
return new CancellationRequest(Outcome.CREATED, "Waiting for staff review");
```

`CancellationRequest` is a small record like `RefundRequest`.

The status itself makes the tool idempotent: a second call finds
`CANCELLATION_REQUESTED` and changes nothing.

An open refund cannot occur for a `PAID` order, because refunds need the status
`DELIVERED`. The rules exclude each other, and a test should prove it. If your
rules ever overlap, decide which one wins in the service, not in the prompt.

Remember to update the prompt in a new version (`prompts/v3`), because `v2`
says the agent cannot cancel orders.

## Exercise 2: Store the pending call

Keep the requested call, and run exactly that call when the customer agrees.

```java
record PendingCall(Long customerId, Prompt prompt, ChatResponse response) {
}

private final Map<String, PendingCall> pending = new ConcurrentHashMap<>();
```

In the loop, instead of only returning `PLEASE_CONFIRM`:

```java
String id = UUID.randomUUID().toString();
pending.put(id, new PendingCall(customerId, prompt, response));
return new ConfirmingResponse(describe(requested), toolCalls, true, id);
```

and a new method:

```java
public ConfirmingResponse confirm(Long customerId, String id) {
    PendingCall call = pending.remove(id);
    if (call == null || !call.customerId().equals(customerId)) {
        throw new IllegalArgumentException("Nothing to confirm");
    }
    ToolExecutionResult result =
            toolCallingManager.executeToolCalls(call.prompt(), call.response());
    // ... continue the loop from result.conversationHistory()
}
```

`remove` makes confirmation single-use, and comparing the customer stops one
customer confirming another's call. Show the customer the real arguments in
`describe(...)`: confirming "a refund for order KRT-10482" means more than
confirming "something".

A map loses everything on restart and does not work across several instances.
It also never expires. In production, use a database table with a time limit.

## Exercise 3: Try another index

```java
.toolIndex(new RegexToolIndex())
```

```java
model.script(toolCall("toolSearchTool", "{\"query\": \"get.*Card\"}"), ...);
```

The Spring AI documentation says `RegexToolIndex` matches tool *names*, so it
needs a strict naming convention, and the model must guess a pattern from a
question. A pattern such as `get.*Card` suits it; a natural-language query such
as "gift card balance" is unlikely to match anything. Keyword and semantic
indexes suit free-text queries better. Try both queries and compare.
