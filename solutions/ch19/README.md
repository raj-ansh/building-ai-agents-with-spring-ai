# Chapter 19 — suggested solutions

## Exercise 1: A guard for the stream

Buffer the tokens of each sentence, check the sentence, then send it:

```java
Flux<ChatEvent> guarded = answer
        .bufferUntil(event -> event.type().equals("token")
                && event.text().matches(".*[.!?]\\s*$"))
        .concatMapIterable(sentence -> {
            String text = sentence.stream().map(ChatEvent::text)
                    .collect(Collectors.joining());
            return ReplyGuardAdvisor.PROMISE.matcher(text).find()
                    ? List.of(ChatEvent.token(ReplyGuardAdvisor.SAFE_REPLY))
                    : sentence;
        });
```

Tool events pass through `bufferUntil` as part of the next sentence; keep them
separate by filtering on the type before buffering, and merge them back as in
Listing 17.2. Make `PROMISE` package-visible or move it to a small public
`ReplyRules` class so both paths share one rule.

What the customer sees: the sentences before the promise, then the safe reply
in place of the promise. Words appear a sentence at a time instead of a token
at a time; on a fast model that is barely visible. Decide whether to stop the
stream after a blocked sentence: a model that just promised a refund is likely
to keep talking about it, so ending with the safe reply and a `done` event is
the more careful choice.

## Exercise 2: Least data for the conversation agent

Give the customer agent its own view of an order, without the free-text note:

```java
@Tool(name = "findOrder", description = "...")
public OrderView findOrder(String orderId, ToolContext context) {
    OrderSummary order = orders.find(customerId(context), orderId);
    return OrderView.withoutNotes(order);       // no deliveryNote field
}
```

Then run `InjectionDefenseExperiment` again. The injected text no longer reaches
the model, so every design should stop promising the refund, because there is
nothing left to obey. The defences are still needed for everything else the
agent reads: policy passages, emails in the inbox (Chapter 13), web pages and
other agents' answers (Chapter 16). Least data removes one channel; spotlighting
and output filtering cover the channels you cannot remove.

## Exercise 3: Sign in with an identity provider

Add the OAuth 2.0 client starter and register the development authorization
server of Chapter 12 (`opspilot-auth-server`, port 9000):

```yaml
spring:
  security:
    oauth2:
      client:
        registration:
          kartly:
            client-id: opspilot-chat
            client-secret: ${KARTLY_CHAT_CLIENT_SECRET:}
            authorization-grant-type: authorization_code
            scope: openid, email
        provider:
          kartly:
            issuer-uri: http://localhost:9000
```

Replace `.formLogin(withDefaults())` with `.oauth2Login(withDefaults())`, and
register a matching client on the authorization server, with redirect URI
`http://localhost:8088/login/oauth2/code/kartly` and the `openid` and `email`
scopes. `CustomerIdResolver` keeps working if the principal's name is the
email: map it with a custom `OidcUserService` that sets the `email` claim as
the name attribute, or read `OidcUser.getEmail()` in the resolver. Remove the
demo users; keep HTTP Basic only for tests, or replace it with bearer tokens
(`oauth2ResourceServer`) for scripts.
