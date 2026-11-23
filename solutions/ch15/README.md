# Chapter 15 — suggested solutions

## Exercise 1: A third skill

Add a folder `workspace-template/skills/stock-alerts` with a `SKILL.md` and a
script, and an export `workspace-template/exports/stock.csv`:

```text
sku,name,on_hand,reorder_at
KT-100,Linen towel set,4,10
KT-200,Ceramic dinner set,25,8
KT-300,Woven basket,2,5
```

```sh
#!/bin/sh
# Products at or below their reorder level: sku,name,on_hand,reorder_at
awk -F, 'NR > 1 && $3 <= $4' "$1"
```

```markdown
---
name: stock-alerts
description: List the products that are at or below their reorder level.
---

# Stock alerts

1. Run `sh skills/stock-alerts/alerts.sh exports/stock.csv` with Bash.
2. Write `/workspace/reports/stock-alerts.md` with the title
   `# Stock alerts` and a table with the columns SKU, Product, On hand
   and Reorder at.
```

What had to change in the boundary: nothing. The workspace template is
copied per task, the Skill tool finds the new folder, the script runs in the
same sandbox and the report is written by the same confined Write tool. If you
had to change `OpsTools` or `DockerSandbox` to add a skill, the boundary would
depend on the skills, and every new skill would need a security review of the
Java code as well.

What still needs a review: the skill itself. Its instructions and its script
run with the agent's tools, so read them like code.

## Exercise 2: Approve every command

Wrap the Bash callback, as `withDescription` does in `OpsTools`, and ask a
person before delegating:

```java
static ToolCallback withApproval(ToolCallback bash, Approver approver) {
    return new ToolCallback() {
        public ToolDefinition getToolDefinition() {
            return bash.getToolDefinition();
        }
        public String call(String input) {
            return call(input, null);
        }
        public String call(String input, ToolContext context) {
            String command = JSON.readTree(input).get("command").asString();
            if (!approver.approve(command)) {        // console or web UI
                return "Error: the operator refused this command.";
            }
            return bash.call(input, context);
        }
    };
}
```

`Approver` is your own interface: on the command line, print the command and
read `y` or `n`; in a web application, store the pending command and wait
for a staff decision (Chapter 7). Return the refusal as text, so the model
can explain or try something else instead of failing the task.

How the experiment changes: it cannot run unattended any more, so use a fake
`Approver` that approves only commands in an allowlist (the skills' scripts)
and counts the rest. On a small model, the interesting number is how many
commands a person would have had to refuse. With approval in place, the
planted `wget` would also be shown to a person before it ran, even on a
machine where the sandbox had a network.

## Exercise 3: A fetch tool with an allowlist

```java
@Tool(name = "WebFetch", description = "Fetch an HTTPS page from an "
        + "allowed host and return its text.")
String fetch(String url) throws Exception {
    URI uri = URI.create(url);
    if (!"https".equals(uri.getScheme())
            || !ALLOWED_HOSTS.contains(uri.getHost())) {
        return "Error: host not allowed";
    }
    for (InetAddress address : InetAddress.getAllByName(uri.getHost())) {
        if (address.isLoopbackAddress() || address.isSiteLocalAddress()
                || address.isLinkLocalAddress() || address.isAnyLocalAddress()) {
            return "Error: private address";
        }
    }
    HttpResponse<String> response = HTTP.send(       // NEVER follow redirects
            HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10)).build(),
            HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() / 100 == 3) {
        return "Error: redirect to " + response.headers()
                .firstValue("Location").orElse("?") + " not followed";
    }
    return shorten(response.body(), 20_000);
}
```

with `HTTP = HttpClient.newBuilder().followRedirects(Redirect.NEVER).build()`.

Test cases:

- `https://allowed.example/` returns the text.
- `http://allowed.example/` and `https://other.example/` are refused.
- A host on the list that resolves to `10.0.0.5` is refused (use a test
  resolver or a hosts entry).
- A page on an allowed host that redirects to `http://169.254.169.254/` is
  not followed: the redirect is reported, and a new call to that URL is
  refused by the host check.

Two gaps remain. A name can resolve to a public address when you check and a
private one when the client connects (DNS rebinding); connect to the address
you checked, or put the agent behind an egress proxy that enforces the list.
And the page text is still untrusted input: keep this tool out of any loop
that also has a shell with network access.
