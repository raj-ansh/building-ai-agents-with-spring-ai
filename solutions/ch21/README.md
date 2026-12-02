# Chapter 21 — suggested solutions

## Exercise 1: A circuit breaker

Count failed primary calls in a row. After three, skip the primary for 30
seconds; the first call after that tries it again:

```java
static final int TRIP_AFTER = 3;
static final Duration OPEN_FOR = Duration.ofSeconds(30);

private final AtomicInteger failuresInARow = new AtomicInteger();
private volatile long skipPrimaryUntil = System.nanoTime();

@Override
public ChatResponse call(Prompt prompt) {
    if (System.nanoTime() - skipPrimaryUntil < 0) {
        return fallback.call(forFallback(prompt));
    }
    try {
        ChatResponse response = primary.call(prompt);
        failuresInARow.set(0);
        return response;
    } catch (RuntimeException e) {
        if (!worthFallingBack(e)) {
            throw e;
        }
        if (failuresInARow.incrementAndGet() >= TRIP_AFTER) {
            skipPrimaryUntil = System.nanoTime() + OPEN_FOR.toNanos();
            failuresInARow.set(0);
            log.warn("Primary model skipped for {}", OPEN_FOR);
        }
        recordFallback(e);
        return fallback.call(forFallback(prompt));
    }
}
```

Compare with `System.nanoTime() - skipPrimaryUntil < 0`, not with `<`, because
`nanoTime` values may overflow; their difference does not. Do the same in
`stream()`.

In `anOverloadedClaudeFallsBackForEachModelCall` nothing changes: the turn has
two model calls, and the breaker opens only after the third failed one, so
Claude still receives six requests. Ask a second question in the test: its
first model call fails a third time (three more requests, nine in total), the
breaker opens, and every later call goes straight to the fallback. During a
long outage, that saves about one and a half seconds of failed attempts per
model call.

The breaker is state that outlives a request, and in tests it outlives a test. When we
added it, three other tests in `FallbackTest` failed: the breaker opened in one test,
and the next tests found Claude skipped. Give the class a `reset()` for tests, or
pass it a `Clock`, and reset it in `@BeforeEach`.

Count the breaker's state in a metric too. A breaker that is open all day is
an outage, even if every customer got an answer.

## Exercise 2: A limit for all streams

A semaphore in `ActiveStreams` counts all streams. `tryStart` takes a permit
first, and `finish` gives it back:

```java
private final Semaphore allStreams;

ActiveStreams(ChatApiProperties props) {
    this.allStreams = new Semaphore(props.maxStreams());
}

/** null: this customer has a reply running; FULL: too many in total. */
Mono<Void> tryStart(Long customerId) {
    if (!allStreams.tryAcquire()) {
        throw new ChatApiErrors.Full();
    }
    Sinks.Empty<Void> stop = Sinks.empty();
    if (running.putIfAbsent(customerId, stop) != null) {
        allStreams.release();
        return null;
    }
    return stop.asMono();
}

void finish(Long customerId) {
    if (running.remove(customerId) != null) {
        allStreams.release();
    }
}
```

Add `maxStreams` to `ChatApiProperties` (`opspilot.chat.max-streams`; also in
`ChatStreamServiceTest`, which creates both by hand), and a
handler in `ChatApiErrors` that answers `Full` with 503 and a `Retry-After`
header, like `UnavailableErrors`. The per-customer case stays a 429: that
customer is the one who is too fast. The total case is a 503: the service is
full, whoever asks.

`finish` must release only when it removes an entry. `doFinally` can run for a
stream that never started; releasing twice would grow the limit by one each
time.

## Exercise 3: Your own worst case

With Claude, one model call takes at most
`(max-retries + 1) x timeout + the SDK's waits`. The SDK waits 0.5 s, then 1 s,
growing to 8 s, unless a `retry-after` header says otherwise.

Suppose the dashboard shows a p95 of 9 s for Claude calls in OpsPilot. A
timeout of 20 s leaves room for slow answers. With `max-retries: 1`, one call
takes at most 2 x 20 + 0.5 = 40.5 s, and three calls 121.5 s: too long. With
`max-retries: 0`, one call takes at most 20 s and three calls 60 s, within the
budget, but a single 529 then goes straight to the fallback.

There is no setting that is both patient and fast. Choose a budget per turn,
not per call, and decide what happens when it runs out: the fallback, or the
503. A `retry-after` header can still exceed any budget; for those, keep
`max-retries` low and let the fallback answer.
