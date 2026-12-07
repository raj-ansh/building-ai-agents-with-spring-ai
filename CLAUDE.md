# OpsPilot: instructions for coding agents

OpsPilot is the companion code of *Building AI Agents with Spring AI*: a
customer-support agent for Kartly, an online shop. Java 21, Spring Boot 4.2,
Spring AI 2.1 on `main` (the chapter tags use 2.0.3), Maven multi-module,
PostgreSQL 17 with pgvector.

## Build and test

- Start the local stack first: `docker compose up -d postgres ollama`.
  Local settings live in `.env`: never read or print it; ask the developer.
- Unit tests of one module: `mvn -pl opspilot-chat -am test
  -Dtest=<TestClass> -Dsurefire.failIfNoSpecifiedTests=false`.
- Everything: `mvn verify` (about an hour; the `*IT` tests call a real
  model on Ollama and are slow on a CPU).
- Tests that need a model use a fake server, not a real model:
  `FakeClaude` (Anthropic API) or `FakeBedrock` (Converse API). Script the
  replies; assert on the requests.

## Where things are

- `opspilot-core`: orders, customers, refunds. `opspilot-tools`: tools.
- `opspilot-memory`, `opspilot-knowledge`: memory; policies and search.
- `opspilot-chat`: the application. Agent turns in `ConversationService`;
  `chat.guard` (security), `chat.observe` (cost, traces), `chat.reliable`
  (retries, fallback), `chat.rollout` (rollout, inventory).
- Database changes: a new Flyway migration `V<n>__<name>.sql` in the module
  that owns the table. Never edit a migration that exists.

## Rules

- Spring AI 2.1 APIs on `main`. Not sure a class or property exists? Check
  the jar; do not guess. New code: no deprecated APIs (chat memory is
  deprecated in 2.1; new memory code uses session memory).
- Constructor injection, records for data, package
  `com.rajkumarpanda.agents`. No line over 80 characters.
- Secrets come from environment variables. Never put a key in a file.
- A tool gets the customer from the `ToolContext`, never from the model.
- Every tool is read-only or acting: add its name to `READ_ONLY_TOOLS` or
  `ACTING_TOOLS` in `ConversationService`; `ToolRulesTest` fails until you
  do. An acting tool that moves money also goes into
  `ConfirmingAgentService.NEEDS_CONFIRMATION`. Use the `add-tool` skill.
- A behavior change comes with a test that fails without it. Run the tests
  you touched before you say you are done.
