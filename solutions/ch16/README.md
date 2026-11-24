# Chapter 16 — suggested solutions

## Exercise 1: Hand back

Keep the owner of each conversation next to its memory. A small table, or a
map keyed by conversation ID for a first version, is enough:

```java
record Owner(String conversationId, String agent) {}

public TeamAnswer handle(Long customerId, String conversationId,
        String message) {
    String owner = owners.find(conversationId)        // null: no owner yet
            .orElseGet(() -> route(classifier.classify(message)));
    owners.save(conversationId, owner);
    TeamAnswer answer = askOwner(owner, customerId, message);
    if (handedBack(answer)) {                          // see below
        owners.delete(conversationId);
    }
    return answer;
}
```

Give each specialist a tool that ends its ownership:

```java
@Tool(name = "handBack", description = """
        Use when the customer's question is not about your area. The
        customer goes back to the front desk.""", returnDirect = true)
String handBack(@ToolParam(description = "One sentence: why") String why) {
    handedBack.set(true);                              // per-request flag
    return "Let me pass you to a colleague who can help with that.";
}
```

`returnDirect = true` ends the specialist's loop with this text. The desk then
clears the owner and, on the next message, routes again. A safer variant
re-routes immediately in the same request, at most once, so the customer
does not have to repeat the question.

In the experiment, cases 4 and 5 need two specialists (stock and orders). With
hand-back, the first specialist can answer its half and hand back; the second
half needs a second message from the customer, or the immediate re-route
above. Count the extra classification calls: each hand-back costs one.

## Exercise 2: A parallel supervisor

The supervisor's model decides which specialists to ask, so it cannot be
made parallel from outside the loop without changing the design. Two options:

1. **Parallel tool calls.** Some models request several tool calls in one
   response. Spring AI's default tool-calling manager runs them one after
   another (Chapter 7). Wrap the team tools so each call is submitted to a
   virtual-thread executor, and collect the futures before returning the
   tool results. This helps only when the model asks for several tools in
   one response; `llama3.2:3b` rarely does.
2. **Plan, then fan out.** Let the supervisor first return a structured plan
   (which specialists, which questions), run those calls in parallel as in
   Chapter 14's `runAll`, then let the supervisor write the answer from the
   notes. That is orchestrator-workers with agents as workers.

```java
try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
    List<Future<String>> answers = plan.questions().stream()
            .map(q -> pool.submit(() -> team.ask(q.agent(), q.text())))
            .toList();
    for (Future<String> answer : answers) {
        answer.get(2, TimeUnit.MINUTES);               // notes are recorded
    }
}
```

`CaseNotes` is already safe for this: it uses a `CopyOnWriteArrayList`.
Expect cases 4 and 5 to take about as long as the slower specialist instead
of the sum of both. On one CPU-bound Ollama with `OLLAMA_NUM_PARALLEL=1`,
the calls still queue at the model server, so you will see little gain
locally; against a hosted model they really run at once.

## Exercise 3: Task ownership

The starter's request handler bean loses the provider (Chapter 16, 16.4), so
build the handler yourself and replace the starter's bean:

```java
@Bean
RequestHandler requestHandler(AgentExecutor executor, TaskStore tasks,
        QueueManager queues, PushNotificationConfigStore pushConfigs,
        MainEventBusProcessor processor,
        @Qualifier("a2aInternalExecutor") Executor a2aExecutor,
        TaskOwners owners) {
    return DefaultRequestHandler.builder()
            .agentExecutor(executor)
            .taskStore(tasks)
            .queueManager(queues)
            .pushConfigStore(pushConfigs)
            .mainEventBusProcessor(processor)
            .executor(a2aExecutor)
            .eventConsumerExecutor(a2aExecutor)
            .authorizationProvider(owners)
            .authorizationRequired(true)
            .build();
}
```

Check two things in a test before you rely on it:

- After startup, the handler still has the provider. The SDK's
  `@PostConstruct` method resets it when Spring calls it. If it does, return
  the handler from a factory that Spring does not post-process, or set the
  provider again in a `SmartInitializingSingleton`.
- `TaskOwners.checkCreate` needs the caller. spring-ai-a2a puts the HTTP
  headers into the call context's state under `"headers"`; read the API key
  there and map it to a caller, as `CallerKeys` does.

`TaskOwners` stores `taskId -> caller` in `recordOwnership`, and
`checkRead`/`checkWrite` compare the current caller with the stored one. The
test: caller A sends a message and gets a task ID; caller B calls `GetTask`
with that ID and must get "Task not found"; caller A gets the task.
