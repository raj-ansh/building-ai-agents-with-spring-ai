# Chapter 6 — suggested solutions

## Exercise 1: A new tool

Add to `OrderTools`:

```java
@Tool(name = "totalSpent", description = """
        Add up the total price of all the customer's orders, except
        cancelled ones. Use it when the customer asks how much they have
        spent at Kartly.""")
public BigDecimal totalSpent(ToolContext context) {
    return orderService.ordersOfCustomer(customerId(context)).stream()
            .filter(o -> o.status() != OrderStatus.CANCELLED)
            .map(OrderSummary::total)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
}
```

Do the arithmetic in Java. Models are unreliable at adding numbers; a tool
returns an exact result.

A scripted test in `AgentServiceTest`:

```java
@Test
void addsUpTheCustomersOrders() {
    model.script(toolCall("totalSpent", "{}"),
            text("You have spent 84.50 at Kartly."));

    agent.handle(1L, "How much have I spent?");

    assertThat(model.lastToolResponses().getFirst().responseData())
            .isEqualTo("84.50");
}
```

Customer 1 has orders of 49.00 and 35.50, so the total is 84.50.

## Exercise 2: Spoil a description

With "Gets orders" as the description, small models may still pick
`listMyOrders`, because the name is clear and there are few tools. Look for the
subtler damage: the model may call it when `findOrder` was the better choice,
or call `findOrder` with an invented ID. Run each question several times; one
run proves nothing. The lesson: the name and the description work together, and
small models depend on them more than large ones. Restore the description.

## Exercise 3: The other limit behaviour

```yaml
spring:
  ai:
    tools:
      limits:
        on-limit-exceeded: return-error-response
```

With `return-error-response`, the over-limit tool call is skipped, and the limit
message goes back to the model as the tool result. The loop continues so the
model can wrap up. `ScriptedChatModel` asks for tools forever, so it never wraps
up by itself: end the script with a text step, for example

```java
model.script(toolCall("listMyOrders", "{}"), toolCall("listMyOrders", "{}"),
        toolCall("listMyOrders", "{}"), toolCall("listMyOrders", "{}"),
        text("Sorry, I could not finish that."));
```

and assert that the answer is the model's text and that the fourth tool result
contains the limit message rather than order data. This shows the risk of this
mode too: a model that keeps asking keeps costing money, so the first behaviour
is the safer default.
