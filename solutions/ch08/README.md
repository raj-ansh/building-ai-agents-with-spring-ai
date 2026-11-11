# Chapter 8 — suggested solutions

## Exercise 1: Summarise without the community library

Wrap the existing `ChatMemory` and compact inside `add`:

```java
public void add(String conversationId, List<Message> messages) {
    delegate.add(conversationId, messages);
    List<Message> all = delegate.get(conversationId);
    if (all.size() < 16) {
        return;
    }
    List<Message> old = all.subList(0, 10);
    String summary = chatClient.prompt()
            .system("Summarise this conversation in at most five sentences."
                    + " Keep facts, decisions and open questions.")
            .user(render(old))
            .call()
            .content();
    List<Message> compacted = new ArrayList<>();
    compacted.add(new UserMessage("Summary of our conversation so far: "
            + summary));
    compacted.addAll(all.subList(10, all.size()));
    repository.saveAll(conversationId, compacted);
}
```

Where should the summary go? First, because it stands for the oldest messages.

Which type? Not a `SystemMessage`. `MessageWindowChatMemory` treats every new
system message as a replacement for the old ones (see its `process` method),
and `MessageChatMemoryAdvisor` moves only the first system message it finds to
the front. A `UserMessage` works with every provider and with the window, which
always cuts at a user message. Make sure the kept part also starts with a user
message (move the cut forward if it does not), so a question and its answer
stay together.

Costs and risks to mention: one extra model call per compaction, a summary
that can be wrong (and is then remembered), and a summary that can carry an
injected instruction from the old messages into every later prompt.

## Exercise 2: Forget one preference

```java
public boolean forget(Long customerId, String key) {
    return jdbc.sql("""
            DELETE FROM customer_preference
            WHERE customer_id = :customer AND pref_key = :key
            """)
            .param("customer", customerId)
            .param("key", key)
            .update() == 1;
}
```

Expose it as `DELETE /api/me/preferences/{key}` for the account page, and as a
`forgetPreference` tool for "please forget my delivery time".

Both are reasonable here. Deleting is the safe direction: it can only reduce
what is stored, and the worst case (a prompt injection deletes a preference)
is an annoyance the customer can undo by saying it again. Compare that with
`rememberPreference`, where a wrong call stores something. The general rule:
the more a tool can add or change, the tighter its controls.

## Exercise 3: Move the advisor inside the loop

```java
MessageChatMemoryAdvisor.builder(chatMemory)
        .order(Ordered.HIGHEST_PRECEDENCE + 1000)
        .build();
```

With the scripted model from ConversationServiceTest (one findOrder call, then
an answer, then a second turn), the JDBC repository logged this warning twice:

```text
WARN ... JdbcChatMemoryRepository : JdbcChatMemoryRepository does not support
tool call messages. Some messages were filtered out for conversation: ...
```

Memory still ends up with only `USER[Where is my lamp?]` and
`ASSISTANT[Your table lamp was delivered.]`, and the next turn's prompt is
SYSTEM, USER, ASSISTANT, USER: no tool messages.

Inside the loop, the advisor runs once per round. It now tries to save the
assistant's tool-call message and the tool results, and the JDBC repository
throws them away. So moving the advisor changes nothing in what is stored; it
only adds a warning and extra writes. To keep tool calls across turns you need
a store that supports them (the community Spring AI Session project, or one of
the repositories the Spring AI documentation lists) and an advisor that does
not drop half of a call.
