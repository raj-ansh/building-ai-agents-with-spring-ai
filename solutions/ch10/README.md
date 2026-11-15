# Chapter 10 — suggested solutions

## Exercise 1: Give the agent today's date

Two ways, both small.

As a tool, next to the others in `ConversationService`:

```java
ToolCallback today = FunctionToolCallback
        .builder("today", () -> LocalDate.now(clock).toString())
        .description("Today's date in the shop's time zone, as YYYY-MM-DD.")
        .inputType(Void.class)
        .toolCallResultConverter(new PlainTextResultConverter())
        .build();
```

This is the same form as Chapter 6's `SupportHoursTool`.

Inject a `Clock` bean (`Clock.system(ZoneId.of("Asia/Kolkata"))`) so tests
can fix the date.

Or in the system prompt: append `"Today is " + LocalDate.now(clock)` to the
text that `ConversationService` already builds from the prompt file and the
customer's preferences.

Which is safer for prompt caching? Chapter 20 caches the start of the
prompt. A date at the end of the system prompt changes once a day, so it
invalidates nothing before it and costs one cache miss per day at most. A
date in the middle of a long, cached system prompt would break the cache for
everything after it. A tool keeps the system prompt fixed, at the price of
one extra tool round when the model needs the date.

The date alone is not enough. To answer "Can I still return it?", the agent
must also call `findOrder` for the delivery date, which it did not do in the
chapter's runs. If it still skips the order lookup, say it in the tool
description of `searchPolicies`: "For a question about one order, also look
the order up."

## Exercise 2: An LLM re-ranker

```java
class ModelReranker implements DocumentPostProcessor {

    private static final Pattern NUMBER = Pattern.compile("\\d{1,2}");

    private final ChatClient chatClient;
    private final int keep;

    ModelReranker(ChatClient.Builder builder, int keep) {
        this.chatClient = builder.build();
        this.keep = keep;
    }

    @Override
    public List<Document> process(Query query, List<Document> documents) {
        String reply = chatClient.prompt().user(u -> u.text("""
                Question: {question}

                Passages:
                {passages}

                Reply with the numbers of the {keep} passages that best
                answer the question, best first, separated by commas.
                Reply with nothing else.""")
                .param("question", query.text())
                .param("passages", PolicyPassages.format(documents))
                .param("keep", keep))
                .call()
                .content();
        List<Document> chosen = new ArrayList<>();
        Matcher m = NUMBER.matcher(reply == null ? "" : reply);
        while (m.find() && chosen.size() < keep) {
            int n = Integer.parseInt(m.group());
            if (n >= 1 && n <= documents.size()
                    && !chosen.contains(documents.get(n - 1))) {
                chosen.add(documents.get(n - 1));
            }
        }
        // If the model's reply is unusable, keep the vector order.
        return chosen.isEmpty()
                ? documents.subList(0, Math.min(keep, documents.size()))
                : chosen;
    }
}
```

Add a fifth variant to `RagExperiment` that uses it. What it costs: one more
model call per question, whose prompt holds all eight candidate passages,
roughly twice the size of the final answer prompt. On a laptop CPU with
`llama3.2:3b`, expect the time per question to grow by about as much as the
answer itself takes. Whether it improves the answers depends on the model;
the point of the exercise is that you can now find out instead of guessing.

## Exercise 3: Act on citation problems

```java
PolicyAnswer ask(String question, Advisor rag) {
    PolicyAnswer first = answer(question, rag, systemPrompt);
    if (first.problems().isEmpty()) {
        return first;
    }
    PolicyAnswer second = answer(question, rag, systemPrompt
            + "\n\nCite only passage numbers that appear above the "
            + "question. Every fact needs a citation.");
    return second.problems().isEmpty() ? second
            : new PolicyAnswer("I could not find a reliable answer in "
                    + "Kartly's policies. Please ask our support team.",
                    List.of(), second.problems());
}
```

`answer(...)` is the old body of `ask(...)`, with the system prompt as a
parameter.

How often does the retry fix it? Count it with `RagExperiment`: in the
chapter's runs, 6 to 11 of 24 answers per setting had citation problems, so
there is enough to measure. Two things to watch: the retry doubles the cost
of exactly the answers that were already shaky, and "no citation" is also
what an honest "I do not know" produces when passages were retrieved. Do
not turn an honest refusal into a canned message without looking at a few
cases first.
