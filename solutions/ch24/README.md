# Chapter 24 solutions

Tested on 2026-12-06 without Claude Code: the hook with JSON on standard input, the test with Maven.

## 1. Protect the migrations

A `PreToolUse` hook runs before the tool. Exit code 2 there blocks the call, and Claude reads the reason from
standard error. Save it as `.claude/hooks/ProtectMigrations.java`:

```java
class ProtectMigrations {

    static final Pattern FILE_PATH =
            Pattern.compile("\"file_path\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    public static void main(String[] args) throws Exception {
        Matcher match = FILE_PATH.matcher(
                new String(System.in.readAllBytes()));
        if (!match.find()) {
            return;
        }
        Path file = Path.of(match.group(1).replace("\\\\", "\\"));
        String name = file.getFileName().toString();
        boolean migration = file.toString().replace('\\', '/')
                .contains("/db/migration/") && name.matches("V\\d+__.*\\.sql");
        if (migration && Files.exists(file)) {
            System.err.print(name + " may already be applied to a database."
                    + " Do not change it: add a new migration V<n>__...sql.");
            System.exit(2);
        }
    }
}
```

Register it next to the line-length hook in `.claude/settings.json`:

```json
"PreToolUse": [
  {
    "matcher": "Edit|Write",
    "hooks": [
      {
        "type": "command",
        "command": "java",
        "args": ["${CLAUDE_PROJECT_DIR}/.claude/hooks/ProtectMigrations.java"]
      }
    ]
  }
]
```

"Exists" is a simple stand-in for "applied": a migration that you just created in this branch is blocked too once it
is on disk. A stricter hook would ask git whether the file is in the main branch.

Result: an edit of `V11__handover.sql` exits 2 with the message above; `V12__returns.sql` (new) and a Java
file exit 0.

## 2. The customer comes from the context

Spring AI builds each tool's input schema from the method's parameters; a `ToolContext` parameter is not part of it.
So the rule "the model never chooses the customer" can be tested on the schemas:

```java
    @Test
    void noToolAsksTheModelForACustomer() {
        assertThat(conversations.toolDefinitions())
                .extracting(ToolDefinition::inputSchema)
                .noneMatch(schema -> schema.toLowerCase()
                        .contains("\"customerid\""));
    }
```

The class has the same setup as `ToolRulesTest` (`@SpringBootTest`, `PostgresTestContainer`, a mocked
`EmbeddingModel`), so Spring reuses one application context for both.

Result: passes (the eight tools take the customer from the context); `ToolRulesTest` then ran in 0.06 s on the
same context.

## 3. Your own CLAUDE.md

No single answer. A useful test of each line: would an experienced developer who joins the team need to be told
this, or would they see it in the code? Keep the first kind. Rules about safety (who may do what, which data
leaves the system) deserve a test as well.
