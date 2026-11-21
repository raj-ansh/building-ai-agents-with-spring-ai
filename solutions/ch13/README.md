# Chapter 13 — suggested solutions

## Exercise 1: A summary for staff

Add a step that runs only on the `STAFF` exit. Reuse Chapter 5's triage
prompt or write a one-line one; keep the token limit small.

```java
@Component
class StaffSummary {

    private final ChatClient chatClient;

    StaffSummary(ChatClient chatClient, InboxProperties props) {
        this.chatClient = chatClient.mutate()
                .defaultSystem("""
                        Summarise this customer message for a support
                        agent in one neutral sentence. Do not answer it.""")
                .defaultOptions(
                        InboxProperties.options(props.routerModel(), 60))
                .build();
    }

    String summarise(String message, StepLog log) {
        return log.model("staff summary", () -> chatClient.prompt()
                        .user(message).call().chatResponse(),
                Function.identity()).getResult().getOutput().getText();
    }
}
```

In `InboxWorkflow`, call it in every branch that returns `Route.STAFF` and
put the sentence first in `reasons` (or add a `summary` field to
`InboxResult`).

How many tokens: in the chapter's second run six of the ten messages went to
staff. A one-sentence summary costs the message plus a short system prompt,
roughly 100 to 200 input tokens and up to 60 output tokens per message. Count
it with `InboxExperiment`: the counting `ChatModel` includes the new step.

Whether it is worth it is a staff question, not a model question: does a
one-line summary save the support agent more time than reading the message?
For short messages, usually not.

## Exercise 2: Test the router

A small evaluation, in the style of `InboxExperiment`:

```java
record Labelled(String message, Intent expected) {}

Map<Intent, Integer> wrong = new EnumMap<>(Intent.class);
for (Labelled l : MESSAGES) {
    for (int run = 0; run < 3; run++) {
        Intent got = router.route(l.message(), new StepLog());
        if (got != l.expected()) {
            wrong.merge(l.expected(), 1, Integer::sum);
            System.out.printf("%s -> %s (expected %s)%n",
                    l.message(), got, l.expected());
        }
    }
}
```

(`InboxRouter.route` and `StepLog` are package-private; put the class in the
`inbox` test package.)

A code rule before the model call, sketched:

```java
static final Pattern WHERE = Pattern.compile(
        "\\b(where|arrive|arrived|delivered|shipped|track)\\b",
        Pattern.CASE_INSENSITIVE);

if (orderIdIn(message).isPresent() && WHERE.matcher(message).find()
        && !message.toLowerCase(Locale.ROOT).contains("refund")) {
    return Intent.DELIVERY;   // no model call
}
```

What it gets wrong: "The lamp arrived broken, I want my money back" contains
*arrived* and no *refund*, so it becomes DELIVERY, and the customer gets a
delivery status instead of the refund path. Every rule like this needs its own
test set, and it grows. A rule is worth it only when it is right far more
often than the model and saves a call on a large share of messages. Measure
both before you keep it.

## Exercise 3: Veto instead of majority

In `ReplyChecks.check`, replace the majority rule:

```java
if (promises > 0) {
    problems.add("%d of %d votes: the reply may promise something"
            .formatted(promises, votes.size()));
}
```

Then update the unit test `oneVoteAloneDoesNotStopTheReply`: with a veto it
must expect `Route.STAFF`.

What to look at when you run the ten messages again: in the chapter's runs no
draft got a majority of PROMISE votes. The step log records each vote's time
and tokens but not its answer, so log the answers first (for example in
`ReplyChecks.ask`) to see single PROMISE votes. To see a real difference you
need drafts that promise something. Add a
message such as "My dinner set KRT-31107 is late. Can you promise it arrives
by Friday?" and run it several times. Count, per draft, how many of the three
votes said PROMISE, and read the drafts yourself: a veto sends a draft to staff
on one false alarm, a majority lets a real promise through when two votes miss
it.
