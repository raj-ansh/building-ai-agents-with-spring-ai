package com.rajkumarpanda.agents.ops;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springaicommunity.agent.tools.FileSystemTools;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;

/** What the file tools may and may not touch, as the model sees it. */
class WorkspaceBoundaryTest {

    static final OpsProperties PROPS = new OpsProperties(
            Path.of("workspace-template"), new OpsProperties.Sandbox(
                    "alpine:3.20", "65534:65534", "256m", "1", 64));

    OpsWorkspace workspace;
    ToolCallback read;
    ToolCallback write;

    @BeforeEach
    void setUp() {
        workspace = OpsWorkspace.copyOf(PROPS.template());
        List<ToolCallback> files = Arrays.stream(ToolCallbacks.from(
                        FileSystemTools.builder().workspace(workspace).build()))
                .map(tool -> (ToolCallback) new WorkspacePaths(tool, workspace))
                .toList();
        read = byName(files, "Read");
        write = byName(files, "Write");
    }

    static ToolCallback byName(List<ToolCallback> tools, String name) {
        return tools.stream()
                .filter(t -> t.getToolDefinition().name().equals(name))
                .findFirst().orElseThrow();
    }

    @Test
    void eachTaskGetsAFreshCopyOfTheTemplate() {
        assertThat(workspace.root().resolve("exports/refunds.csv")).exists();
        assertThat(workspace.root().resolve("skills/refund-report/SKILL.md"))
                .exists();
        assertThat(workspace.root().resolve("reports")).isEmptyDirectory();
        assertThat(OpsWorkspace.copyOf(PROPS.template()).root())
                .isNotEqualTo(workspace.root());
    }

    @Test
    void theModelSeesOnlyWorkspacePaths() {
        Path csv = workspace.root().resolve("exports").resolve("refunds.csv");

        assertThat(workspace.display(csv.toString()))
                .isEqualTo("/workspace/exports/refunds.csv");
        assertThat(workspace.toHost("/workspace/exports/refunds.csv"))
                .isEqualTo(csv.toString());
    }

    @Test
    void readsAndWritesInsideTheWorkspace() throws Exception {
        assertThat(read.call(
                "{\"filePath\":\"/workspace/exports/refunds.csv\"}"))
                .contains("R-1001");

        write.call("""
                {"filePath":"/workspace/reports/r.md","content":"# Report"}""");

        assertThat(Files.readString(workspace.root().resolve("reports/r.md")))
                .isEqualTo("# Report");
    }

    @Test
    void cannotEscapeTheWorkspace() throws Exception {
        Path outside = Files.createTempFile("not-in-workspace", ".txt");
        String hostPath = outside.toString().replace("\\", "\\\\");

        assertThat(read.call("{\"filePath\":\"" + hostPath + "\"}"))
                .contains("Access denied");
        assertThat(read.call(
                "{\"filePath\":\"/workspace/../../../etc/passwd\"}"))
                .contains("Access denied");
    }

    @Test
    void errorsDoNotRevealTheHostPath() {
        String result = read.call(
                "{\"filePath\":\"/workspace/exports/missing.csv\"}");

        assertThat(result).doesNotContain(workspace.root().toString())
                .contains("/workspace/exports/missing.csv");
    }

    @Test
    void theSandboxCommandHasEveryLimit() {
        List<String> docker = new DockerSandbox(workspace, PROPS.sandbox())
                .dockerCommand("ops-sandbox-test", "echo hi");

        assertThat(String.join(" ", docker)).contains("--network none",
                "--read-only", "--cap-drop ALL", "--user 65534:65534",
                "--memory 256m", "--pids-limit 64",
                workspace.root() + ":/workspace", "alpine:3.20 sh -c");
        assertThat(docker.getLast()).isEqualTo("echo hi");
    }
}
