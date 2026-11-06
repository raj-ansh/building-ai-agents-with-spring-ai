# Chapter 3 — suggested solutions

Changes are shown here, not applied to `opspilot-chat`, so the module stays
identical to the book's listings.

## Exercise 1: A staff assistant

`ChatClient.mutate()` returns a builder that starts from the existing client's
defaults. Add a second bean in `ChatConfig` and give both beans names:

```java
static final String STAFF_PROMPT = """
        You are OpsPilot for Kartly support staff. Answer in short,
        factual bullet points. Include carrier and dates when known.
        """;

@Bean
ChatClient chatClient(ChatClient.Builder builder) {
    return builder
            .defaultSystem(SYSTEM_PROMPT)
            .defaultOptions(ChatOptions.builder().maxTokens(1024))
            .build();
}

@Bean
ChatClient staffChatClient(ChatClient chatClient) {
    return chatClient.mutate()
            .defaultSystem(STAFF_PROMPT)
            .build();
}
```

With two beans of the same type, inject by parameter name or with
`@Qualifier("staffChatClient")`. A test in the style of `AskServiceTest` can
call each client with `prompt("Hi").call().content()` and assert
`model.lastPrompt().getSystemMessage().getText()` for each one.

`mutate()` copies the defaults (here `maxTokens` 1024) and replaces only what
you set. The original `chatClient` bean is unchanged.

## Exercise 2: A bigger context

```yaml
spring:
  ai:
    ollama:
      chat:
        num-ctx: 8192
```

After a request, `docker compose exec ollama ollama ps` shows `8192` in the
`CONTEXT` column instead of `4096`. The `SIZE` column grows too, because the
model needs memory for each token of context (its KV cache). On a machine with
little RAM, a large `num-ctx` can push the model out of memory or slow it down.
That is the trade-off Chapter 2 describes: a bigger window costs resources.

## Exercise 3: Order history

Add an optional `customerId` to the request and a branch in `userMessage`:

```java
public record AskRequest(String question, String orderId, Long customerId,
        Boolean brief) { ... }
```

```java
if (request.customerId() != null) {
    String orders = orderService.ordersOfCustomer(request.customerId())
            .stream()
            .map(AskService::describe)
            .collect(Collectors.joining("\n"));
    return """
            Orders of this customer, newest first:
            %s

            Customer question: %s
            """.formatted(orders.isEmpty() ? "No orders." : orders,
                    request.question());
}
```

Test it with the stub model: ask with `customerId` 1 and assert that the user
message contains both `KRT-20931` and `KRT-10482`, in that order.

A real system must not trust a `customerId` sent by the client: take it from
the authenticated user. Chapter 19 adds Spring Security for this.
