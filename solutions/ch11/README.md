# Chapter 11 — suggested solutions

## Exercise 1: A write tool, done carefully

```java
@McpTool(name = "addCaseNote", description = """
        Add a short note to the case file of one order, for other staff.
        Write facts only. The note is never shown to the customer.""",
        annotations = @McpAnnotations(title = "Add a case note",
                readOnlyHint = false, destructiveHint = false,
                idempotentHint = false, openWorldHint = false))
public String addCaseNote(
        @McpToolParam(description = "Order ID, for example KRT-10482")
        String orderId,
        @McpToolParam(description = "The note, at most 500 characters")
        String note) {
    if (orders.findOrder(orderId).isEmpty()) {
        throw new IllegalArgumentException("No order " + orderId);
    }
    if (note.isBlank() || note.length() > 500) {
        throw new IllegalArgumentException("A note has 1 to 500 characters");
    }
    caseNotes.add(orderId, note.strip(), "mcp");
    return "Note added.";
}
```

The hints: it changes data, so `readOnlyHint = false`. It only adds, never
overwrites or deletes, so `destructiveHint = false`. Calling it twice adds two
notes, so `idempotentHint = false`. It touches only Kartly's database, so
`openWorldHint = false`. A host can use these to ask the user before every
call.

What to check, given that a model wrote the note:

- **The order exists**, and the length is limited, as above.
- **Who wrote it.** The note needs an author. In this chapter the server
  cannot know who called it, so the sketch writes "mcp". Chapter 12's
  authentication gives you the real caller.
- **What it may contain.** The note is shown to other staff, and possibly to
  a model later. Store it as plain text and never render it as HTML. Do not
  let it become an instruction to anyone: when you show it to a model, mark it
  as data, as `findOrder`'s description does for delivery notes.
- **An audit trail.** Log the order, the author and the time of every write.

## Exercise 2: Paginate

```java
@McpTool(name = "ordersOfCustomer", description = """
        List the orders of one customer, newest first, 10 at a time.
        If the result says "more": true, call again with the
        nextPage value to get the next 10.""", ...)
public OrderPage ordersOfCustomer(
        @McpToolParam(description = "Kartly customer ID, a number")
        Long customerId,
        @McpToolParam(description = "Page from a previous call; leave "
                + "empty for the first page", required = false)
        Integer page) {
    int p = page == null ? 0 : page;
    List<OrderSummary> all = orders.ordersOfCustomer(customerId);
    List<OrderSummary> slice = all.stream().skip(p * 10L).limit(10).toList();
    boolean more = all.size() > (p + 1) * 10;
    return new OrderPage(slice, more, more ? p + 1 : null);
}

record OrderPage(List<OrderSummary> orders, boolean more,
        Integer nextPage) {
}
```

For a real system, page in the database query instead of in memory. The
description matters as much as the code: a model only pages if the tool tells
it how. Note that MCP's own pagination (the `cursor` on `tools/list` and
similar) is for the protocol's lists, not for your tool results; a tool pages
through its arguments.

## Exercise 3: A health check for STDIO

Extend `KartlyMcpStdioIT`: take `System.nanoTime()` before `client.initialize()`
and after it, and print the difference. Run it a few times; the first run of
the day is slower because the JDK and the operating system have not cached
anything yet.

In this chapter's runs, the server took between 13 and 30 seconds to start,
on a laptop, with the database container already running. Things to try, one
at a time, measuring each:

- **Lazy beans**: `--spring.main.lazy-initialization=true` creates beans when
  they are first used. Startup gets shorter; the first tool call gets slower,
  and configuration errors show up later.
- **Class data sharing (CDS)**: run the application once to create an archive
  of loaded classes, then start it with that archive. The Spring Boot
  reference documentation, "Class Data Sharing", shows the steps for your Boot
  version.
- **Less work at startup**: a STDIO server for one developer does not need
  Flyway to check migrations on every start. Leave migrations to the main
  application with `--spring.flyway.enabled=false`.

Measure before you change anything, and keep only what helps.
