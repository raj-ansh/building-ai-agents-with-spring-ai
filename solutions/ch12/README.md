# Chapter 12 — suggested solutions

## Exercise 1: A second connection

Add a STDIO connection next to the HTTP one in the desk's `application.yml`.
Build the server first; the paths are relative to `code/opspilot-mcp-client`.

```yaml
spring:
  ai:
    mcp:
      client:
        stdio:
          connections:
            kartly-stdio:
              command: java
              args:
                - -jar
                - ../opspilot-mcp-server/target/opspilot-mcp-server-1.0.0-SNAPSHOT.jar
                - --spring.profiles.active=stdio
```

What you should see:

- Both connections offer `findOrder`, `ordersOfCustomer` and `pendingRefunds`.
  Spring AI 2.0.2's default `DefaultMcpToolNamePrefixGenerator` keeps the
  plain name for the connection it reads first and renames the other one,
  for example `alt_1_findOrder`, with a warning in the log.
- With the allowlist from the chapter, `kartly-stdio` has no entry, so none of
  its tools reach the model. Add an entry to allow some of them. Note that the
  allowlist compares the server's original tool name (`tool.name()`), not the
  renamed one.
- The STDIO server takes 13 to 30 seconds to start on a laptop (Chapter 11).
  The MCP SDK waits 20 seconds for `initialize` by default, and Spring AI
  2.0.2 sets only the request timeout from its properties. If the desk fails
  at startup, raise the initialization timeout for that connection:

  ```java
  @Bean
  McpClientCustomizer<McpClient.SyncSpec> slowStdioStart() {
      return (name, spec) -> {
          if ("kartly-stdio".equals(name)) {
              spec.initializationTimeout(Duration.ofMinutes(2));
          }
      };
  }
  ```
- The handlers in the chapter use `clients = "kartly-orders"`, so the STDIO
  connection has no elicitation or sampling capability. That is fine: the
  `stdio` profile is not the `interactive` one and has no such tools.

Which `findOrder` the model gets is decided by connection order, not by you.
That is the reason to allow tools per connection.

## Exercise 2: Keys in a table

A table and a repository, sketched:

```sql
CREATE TABLE mcp_api_key (
    key_id       VARCHAR(40) PRIMARY KEY,
    name         VARCHAR(100) NOT NULL,
    secret_hash  VARCHAR(100) NOT NULL,   -- {bcrypt}$2a$...
    authorities  VARCHAR(200) NOT NULL,   -- comma separated
    expires_at   TIMESTAMP WITH TIME ZONE
);
```

```java
public class JdbcStaffApiKeys
        implements ApiKeyEntityRepository<StaffApiKeys.StaffApiKey> {

    private final JdbcClient jdbc;

    @Override
    public StaffApiKey findByKeyId(String keyId) {
        return jdbc.sql("""
                SELECT key_id, name, secret_hash, authorities
                FROM mcp_api_key
                WHERE key_id = ? AND (expires_at IS NULL OR expires_at > now())
                """)
                .param(keyId)
                .query((rs, n) -> new StaffApiKey(rs.getString(1),
                        rs.getString(2), rs.getString(3),
                        AuthorityUtils.commaSeparatedStringToAuthorityList(
                                rs.getString(4))))
                .optional().orElse(null);
    }
}
```

(`StaffApiKey`'s constructor is package-private in the chapter's code; make it
public or put the repository in the same package.)

Rotation without downtime works because the key ID is part of the key:

1. Insert a second row, `desk2`, with a new secret and the same authorities.
2. Give the desk `KARTLY_MCP_API_KEY=desk2.<new secret>` and restart it.
3. When the logs show no more requests from `desk`, set its `expires_at`, or
   delete the row.

bcrypt is slow on purpose (tens of milliseconds per check). Cache a successful
check for a short time, keyed by a fast hash (SHA-256) of the full key, so that
not every request pays for bcrypt.

## Exercise 3: A person who does not answer

Read the answer on another thread and wait at most two minutes:

```java
private final ExecutorService reader = Executors.newSingleThreadExecutor();

private String askWithin(String question, Duration limit) {
    Future<String> answer = reader.submit(() -> console.ask(question));
    try {
        return answer.get(limit.toSeconds(), TimeUnit.SECONDS);
    } catch (TimeoutException e) {
        answer.cancel(true);
        return null;   // treated as "cancel" below
    } catch (InterruptedException | ExecutionException e) {
        return null;
    }
}
```

In `elicit(...)`, return `new ElicitResult(ElicitResult.Action.CANCEL, null,
null)` when `askWithin` returns null. (A thread blocked in
`BufferedReader.readLine()` does not stop when cancelled; the next line the
person types is then lost. A real desk would use one reader thread that feeds
a queue.)

What happens next:

- The server's `findCustomerOrder` treats every action other than `accept` the
  same way and returns "The staff member did not choose an order." as a
  normal tool result.
- The model gets that text and usually asks the support agent which order the
  customer means, or lists the orders with `ordersOfCustomer`. On llama3.2:3b
  it may also guess. The tool result does not stop it, so the system prompt
  should say: "If no order was chosen, ask; do not pick one."
- Keep the client's limit (two minutes) below the server's
  `spring.ai.mcp.server.request-timeout` (five minutes in the `interactive`
  profile). Otherwise the server gives up first, and the person's late answer
  goes nowhere.
