# OpsPilot — companion code

Companion code for *Building AI Agents with Spring AI* by Rajkumar Panda.

OpsPilot is an AI operations assistant for Kartly, a fictional mid-size e-commerce company.
It answers customers, looks up orders, processes refunds with approval, and helps staff
search policy documents.

## Requirements

- JDK 21 or later
- Maven 3.9+
- Docker Desktop
- Either Ollama (runs in Docker, free) or an Anthropic API key

## Versions

| Component   | Version |
| ----------- | ------- |
| Spring Boot | 4.2.0   |
| Spring AI   | 2.1.0   |
| Java        | 21      |

The book was written and tested on Spring AI 2.0.3 with Spring Boot 4.1.3, and every
chapter tag (`ch01-end` to `ch24-end`) stays on those versions. The `main` branch has moved
to Spring AI 2.1.0; Appendix A of the book, "Moving OpsPilot to 2.1", lists what changed.

## Get the code

```bash
git clone https://github.com/raj-ansh/building-ai-agents-with-spring-ai.git
cd building-ai-agents-with-spring-ai
```

## Quick start

```bash
cp .env.example .env
docker compose up -d
mvn verify
```

`.env` holds your local settings; it is in `.gitignore`, so never commit it. Every example
runs on Ollama, for free; to use Claude, set `OPSPILOT_PROVIDER=anthropic` and
`ANTHROPIC_API_KEY` in `.env`.

On a laptop without a GPU, `mvn verify` takes about an hour, because the `*IT` tests ask a
real local model. If a test fails with `Request cancelled`, give the model more time:
`OPSPILOT_MODEL_TIMEOUT=300s mvn verify`. To skip the slow tests: `mvn verify -DskipITs`.

## One tag per chapter

Each chapter ends with a tag, such as `ch06-end`. To start from any chapter, check out the
previous chapter's tag:

```bash
git checkout ch05-end
```

Exercise solutions live in `solutions/chNN/`.

## Modules

| Module                 | Chapters |
| ---------------------- | -------- |
| `opspilot-raw-loop`    | 2 (plain Java, no Spring) |
| `opspilot-core`        | 3 (Kartly's orders, customers, refunds) |
| `opspilot-chat`        | 3–10, 13–14, 16–24 (the application) |
| `opspilot-tools`       | 6–7      |
| `opspilot-memory`      | 8        |
| `opspilot-knowledge`   | 9–10     |
| `opspilot-mcp-server`  | 11       |
| `opspilot-auth-server` | 12 (development authorization server) |
| `opspilot-mcp-client`  | 12       |
| `opspilot-ops-agent`   | 15 (agent skills) |
| `opspilot-stock-agent` | 16 (A2A server) |
| `opspilot-web`         | 5, 17 (static chat page, served by opspilot-chat) |

Also: `deploy/aws` (Chapter 22) and `CLAUDE.md` with `.claude/` (Chapter 24, Claude Code).

## License

Apache License 2.0. See [LICENSE](LICENSE).

This project is not affiliated with or endorsed by the Spring team, Broadcom, Anthropic,
OpenAI or AWS.
