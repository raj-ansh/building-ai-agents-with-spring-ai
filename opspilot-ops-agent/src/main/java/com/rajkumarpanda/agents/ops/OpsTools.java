package com.rajkumarpanda.agents.ops;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springaicommunity.agent.tools.FileSystemTools;
import org.springaicommunity.agent.tools.ShellTools;
import org.springaicommunity.agent.tools.SkillsTool;
import org.springaicommunity.agent.tools.ToolCallListener;
import org.springaicommunity.agent.tools.ToolCallListeners;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * The tools of one task, each with its boundary: skills from the
 * workspace, file tools confined to it, a shell in the Docker sandbox,
 * and every call written to the audit log.
 */
final class OpsTools {

    /** Replaces the library's long, git-oriented Bash description. */
    static final String BASH = """
            Run one shell command in an Alpine Linux sandbox. The working
            directory is /workspace. There is no network. Only /workspace
            can be written. Use it to run the scripts that skills name.""";

    private OpsTools() {
    }

    static List<ToolCallback> forTask(OpsWorkspace workspace,
            OpsProperties props, ToolCallListener audit) {
        List<ToolCallback> tools = new ArrayList<>();
        // Skills: names and descriptions in the tool description; the
        // full SKILL.md only when the model asks for one.
        tools.add(SkillsTool.builder()
                .addSkillsDirectory(workspace.root().resolve("skills")
                        .toString())
                .workspace(workspace)
                .build());
        // Read, Write, Edit: confined to the workspace, /workspace paths.
        FileSystemTools files = FileSystemTools.builder()
                .workspace(workspace).build();
        Arrays.stream(ToolCallbacks.from(files))
                .map(tool -> new WorkspacePaths(tool, workspace))
                .forEach(tools::add);
        // Bash only, in the sandbox. BashOutput and KillShell are left out:
        // the sandbox runs no background commands.
        ShellTools shell = ShellTools.builder()
                .execBackend(new DockerSandbox(workspace, props.sandbox()))
                .build();
        Arrays.stream(ToolCallbacks.from(shell))
                .filter(tool -> tool.getToolDefinition().name().equals("Bash"))
                .map(tool -> withDescription(tool, BASH))
                .forEach(tools::add);
        return ToolCallListeners.wrapAll(tools, audit);
    }

    static ToolCallback withDescription(ToolCallback tool, String text) {
        ToolDefinition definition = ToolDefinition.builder()
                .name(tool.getToolDefinition().name())
                .description(text)
                .inputSchema(tool.getToolDefinition().inputSchema())
                .build();
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return definition;
            }

            @Override
            public String call(String toolInput) {
                return tool.call(toolInput);
            }

            @Override
            public String call(String toolInput, ToolContext toolContext) {
                return tool.call(toolInput, toolContext);
            }
        };
    }
}
