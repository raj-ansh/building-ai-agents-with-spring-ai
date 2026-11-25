# Chapter 17 — suggested solutions

## Exercise 1: Keep-alive

Merge a heartbeat into the stream, and end it when the reply ends:

```java
Flux<ChatEvent> reply = ...;                  // as in Listing 17.2
Flux<ServerSentEvent<ChatEvent>> events = reply
        .map(event -> ServerSentEvent.builder(event)
                .event(event.type()).build());
Flux<ServerSentEvent<ChatEvent>> heartbeat = Flux
        .interval(Duration.ofSeconds(15))
        .map(n -> ServerSentEvent.<ChatEvent>builder()
                .comment("keep-alive").build());
return Flux.merge(events, heartbeat.takeUntilOther(events.then()));
```

`events.then()` subscribes to `events` a second time, which would start a
second model call. Share the stream first:

```java
Flux<ServerSentEvent<ChatEvent>> shared = events.share();
return Flux.merge(shared, heartbeat.takeUntilOther(shared.then()));
```

A comment line (`: keep-alive`) is ignored by SSE clients, including the
page's `handle` function, which reads only `event:` and `data:` lines.

Test: give a test agent a tool that sleeps for 40 seconds, and check that the
response contains at least two comment lines before the first token. A
`WebTestClient` or `MockMvc` async dispatch with a virtual-time scheduler
keeps the test fast.

## Exercise 2: Markdown answers

Ask for Markdown in the system prompt, then render it in the page with a
Markdown library and a sanitizer, never with `innerHTML` on raw output:

```javascript
import { marked } from 'https://cdn.jsdelivr.net/npm/marked@18.2.0/+esm';
import DOMPurify from 'https://cdn.jsdelivr.net/npm/dompurify@3.2.6/+esm';

answer.innerHTML = DOMPurify.sanitize(marked.parse(text));
```

Render the whole text again on every token, or every few tokens; rendering
fragments breaks lists and code blocks. The check: a test answer containing
`<script>alert(1)</script>` and `<img src=x onerror=alert(1)>` must show no
alert and contain no `script` element or `onerror` attribute after
sanitizing. Keep the test in the page's own test suite (for example with
Playwright), because the server cannot see what the browser renders.

## Exercise 3: Resume after a reload

The server must keep the events of a running reply, keyed by conversation
and event ID, until the reply ends plus a short grace period (a minute is
plenty):

```java
// each event gets an increasing id
ServerSentEvent.builder(event).id(String.valueOf(seq.incrementAndGet()))
```

- On `POST .../stream`, start the reply in the background (not tied to the
  HTTP request), and write each event to a per-conversation buffer, such as
  a `Sinks.many().replay().limit(Duration.ofMinutes(1))`.
- Add `GET .../stream` that reads `Last-Event-ID` and returns the buffered
  events after that ID, then the live ones.
- The client stores the last ID it handled and, after a reload, calls the
  GET endpoint instead of sending the message again.

What it costs: memory for every running reply, a background lifecycle that
no longer ends with the request (so Stop and the timeout matter even more),
and, with several instances, a shared buffer such as Redis Streams, because
the reload may reach another instance. For most chats, showing the stored
history after a reload, as Chapter 17 does, is enough.
