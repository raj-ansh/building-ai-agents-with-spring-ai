# Chapter 5 — suggested solutions

## Exercise 1: A list of items

```java
public record TicketTriage(
        // ... existing fields ...
        @JsonPropertyDescription("Kartly products the customer names, "
                + "for example 'table lamp'. Empty list if none.")
        List<String> mentionedProducts) { ... }
```

A list *inside* a record is fine for native structured output on every
provider; only a list as the whole response (`List<T>` at the top level) is a
problem with OpenAI. On `llama3.2:3b`, expect the products to come back, but
not always in the customer's exact words ("towels" vs "bath towel"). If you
need exact product names, give the model the allowed list in the prompt, or
match names in Java afterwards.

Removing `useProviderStructuredOutput()` makes Spring AI put the schema into
the prompt instead. Compare the input tokens of both versions: the prompt-based
version is larger, because the schema is now text in the prompt.

## Exercise 2: Count the retries

The simplest approach: register the advisor yourself and wrap the call.

```java
public TicketTriage triage(String message) {
    ResponseEntity<ChatResponse, TicketTriage> result = chatClient.prompt()
            .user(message)
            .call()
            .responseEntity(TicketTriage.class,
                    spec -> spec.useProviderStructuredOutput()
                            .validateSchema());
    Usage usage = result.response().getMetadata().getUsage();
    if (usage.getPromptTokens() > singleCallBudget) {
        log.warn("Triage needed a retry ({} input tokens)",
                usage.getPromptTokens());
    }
    return result.entity();
}
```

`responseEntity` gives you both the mapped record and the `ChatResponse`, whose
usage is the sum of all attempts (Section 5.3). Measure a normal single call
once to set `singleCallBudget`. This is a heuristic; for an exact count, write
a small `CallAdvisor` that counts how often `adviseCall` runs per request and
place it after the validation advisor.

## Exercise 3: Stream with usage

```java
@GetMapping(path = "/ask/stream", produces = TEXT_EVENT_STREAM_VALUE)
Flux<ServerSentEvent<Object>> stream(@RequestParam String question,
        @RequestParam(required = false) String orderId) {
    return askService.streamResponses(new AskRequest(question, orderId, false))
            .flatMap(r -> {
                String text = r.getResult() == null ? null
                        : r.getResult().getOutput().getText();
                var events = new ArrayList<ServerSentEvent<Object>>();
                if (text != null && !text.isEmpty()) {
                    events.add(ServerSentEvent.<Object>builder(
                            new Chunk(text)).build());
                }
                Usage u = r.getMetadata().getUsage();
                if (u != null && u.getCompletionTokens() != null
                        && u.getCompletionTokens() > 0) {
                    events.add(ServerSentEvent.<Object>builder(u)
                            .event("usage").build());
                }
                return Flux.fromIterable(events);
            })
            .concatWithValues(ServerSentEvent.builder().event("done").build());
}
```

where `streamResponses` returns `prompt(request).stream().chatResponse()`.
Providers report usage differently while streaming: some put it only on the
last response, some on every response. Check with your provider and keep the
last non-empty value. In the page, listen for the `usage` event with
`source.addEventListener('usage', ...)`.
