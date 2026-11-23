package com.rajkumarpanda.agents.ops;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.springaicommunity.agent.common.exec.ExecBackend;
import org.springaicommunity.agent.common.exec.ExecHandle;
import org.springaicommunity.agent.common.exec.ExecResult;
import org.springaicommunity.agent.common.exec.ExecSpec;

/**
 * Runs every shell command in a new, throw-away Docker container: no
 * network, a read-only root file system, limits on memory, CPU and
 * processes, a non-root user, and only the workspace mounted.
 */
public class DockerSandbox implements ExecBackend {

    private final OpsWorkspace workspace;
    private final OpsProperties.Sandbox settings;

    public DockerSandbox(OpsWorkspace workspace,
            OpsProperties.Sandbox settings) {
        this.workspace = workspace;
        this.settings = settings;
    }

    /** The full docker command line for one shell command. */
    List<String> dockerCommand(String name, String command) {
        List<String> docker = new ArrayList<>(List.of("docker", "run", "--rm",
                "--name", name,
                "--network", "none",                 // no way out
                "--read-only", "--tmpfs", "/tmp",    // writable: /workspace
                "--cap-drop", "ALL",
                "--security-opt", "no-new-privileges",
                "--user", settings.user(),
                "--memory", settings.memory(),
                "--cpus", settings.cpus(),
                "--pids-limit", String.valueOf(settings.pidsLimit()),
                "-v", workspace.root() + ":" + OpsWorkspace.MODEL_ROOT,
                "-w", OpsWorkspace.MODEL_ROOT,
                settings.image(), "sh", "-c"));
        docker.add(command);
        return docker;
    }

    @Override
    public ExecResult run(ExecSpec spec) {
        String name = "ops-sandbox-" + UUID.randomUUID();
        Process process;
        try {
            // No -e options: the host's environment, and its secrets, do
            // not reach the container.
            process = new ProcessBuilder(dockerCommand(name, spec.command()))
                    .start();
        } catch (IOException e) {
            return ExecResult.launchFailed("Docker is not available: "
                    + e.getMessage());
        }
        CompletableFuture<String> out = readAll(process.getInputStream());
        CompletableFuture<String> err = readAll(process.getErrorStream());
        try {
            if (!process.waitFor(spec.timeoutMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                remove(name);
                return ExecResult.timedOut(out.getNow(""), err.getNow(""));
            }
            return ExecResult.completed(process.exitValue(), out.join(),
                    err.join());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            remove(name);
            return ExecResult.interrupted(out.getNow(""), "interrupted");
        }
    }

    /** No background processes: a command must finish within its timeout. */
    @Override
    public ExecHandle start(ExecSpec spec) {
        throw new UnsupportedOperationException(
                "background commands are not allowed in this sandbox");
    }

    private static CompletableFuture<String> readAll(InputStream stream) {
        return CompletableFuture.supplyAsync(() -> {
            try (stream) {
                return new String(stream.readAllBytes(),
                        StandardCharsets.UTF_8);
            } catch (IOException e) {
                return "";
            }
        });
    }

    /** A killed docker client does not stop its container; this does. */
    private static void remove(String name) {
        try {
            new ProcessBuilder("docker", "rm", "-f", name).start()
                    .waitFor(30, TimeUnit.SECONDS);
        } catch (IOException e) {
            // Nothing more to do; the container has --rm.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
