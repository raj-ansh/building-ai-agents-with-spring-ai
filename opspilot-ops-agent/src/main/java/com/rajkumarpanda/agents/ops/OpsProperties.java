package com.rajkumarpanda.agents.ops;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings of the operations agent and its sandbox. */
@ConfigurationProperties("opspilot.ops")
public record OpsProperties(Path template, Sandbox sandbox) {

    /** The Docker container that runs every shell command. */
    public record Sandbox(String image, String user, String memory,
            String cpus, int pidsLimit) {
    }
}
