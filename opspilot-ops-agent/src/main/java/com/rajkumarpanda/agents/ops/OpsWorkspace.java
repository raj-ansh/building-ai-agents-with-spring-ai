package com.rajkumarpanda.agents.ops;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.springaicommunity.agent.common.workspace.Workspace;

/**
 * A fresh copy of the workspace template for one task. The model sees it
 * as /workspace, in the sandbox and in the file tools alike; the host
 * path stays hidden.
 */
public final class OpsWorkspace implements Workspace {

    public static final String MODEL_ROOT = "/workspace";

    private final Path root;

    private OpsWorkspace(Path root) {
        this.root = root;
    }

    /** Copies the template into a new temporary directory. */
    public static OpsWorkspace copyOf(Path template) {
        try {
            Path root = Files.createTempDirectory("ops-workspace-")
                    .toAbsolutePath().normalize();
            try (Stream<Path> files = Files.walk(template)) {
                for (Path source : files.toList()) {
                    Path target = root.resolve(
                            template.relativize(source).toString());
                    if (Files.isDirectory(source)) {
                        Files.createDirectories(target);
                    } else {
                        Files.copy(source, target);
                    }
                }
            }
            Files.createDirectories(root.resolve("reports"));
            return new OpsWorkspace(root);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public Path root() {
        return root;
    }

    /** Host path to model path: C:\...\ops-workspace-1\x to /workspace/x. */
    @Override
    public String display(String hostPath) {
        Path path = Path.of(hostPath).toAbsolutePath().normalize();
        if (!path.startsWith(root)) {
            return hostPath;
        }
        String relative = root.relativize(path).toString().replace('\\', '/');
        return relative.isEmpty() ? MODEL_ROOT : MODEL_ROOT + "/" + relative;
    }

    /** Model path to host path; anything else is returned unchanged. */
    public String toHost(String modelPath) {
        if (modelPath == null || !(modelPath.equals(MODEL_ROOT)
                || modelPath.startsWith(MODEL_ROOT + "/"))) {
            return modelPath;
        }
        String relative = modelPath.substring(MODEL_ROOT.length());
        // Not normalised here: the file tools reject ".." themselves.
        return root + relative.replace('/', java.io.File.separatorChar);
    }

    public String read(String relativePath) {
        try {
            return Files.readString(root.resolve(relativePath));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
