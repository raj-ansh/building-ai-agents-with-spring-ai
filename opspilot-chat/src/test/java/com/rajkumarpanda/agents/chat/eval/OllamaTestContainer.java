package com.rajkumarpanda.agents.chat.eval;

import java.io.IOException;
import java.util.List;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.ollama.OllamaContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Ollama in a test container, so a build needs only Docker. The first run
 * pulls the models (about 2.7 GB) and saves the container as a local
 * image; later runs start that image in seconds.
 */
@TestConfiguration(proxyBeanMethods = false)
public class OllamaTestContainer {

    static final String OLLAMA = "ollama/ollama:0.40.14";
    static final String WITH_MODELS = "opspilot-ollama:0.40.14-models";
    static final List<String> MODELS =
            List.of("llama3.2:3b", "mxbai-embed-large");

    @Bean
    @ServiceConnection
    OllamaContainer ollama() throws IOException, InterruptedException {
        if (!imageExists(WITH_MODELS)) {
            pullModelsAndSave();
        }
        return cpuUnlessAsked(new OllamaContainer(
                DockerImageName.parse(WITH_MODELS)
                        .asCompatibleSubstituteFor("ollama/ollama")));
    }

    private static void pullModelsAndSave()
            throws IOException, InterruptedException {
        try (OllamaContainer fresh = cpuUnlessAsked(
                new OllamaContainer(OLLAMA))) {
            fresh.start();
            for (String model : MODELS) {
                fresh.execInContainer("ollama", "pull", model);
            }
            fresh.commitToImage(WITH_MODELS);
        }
    }

    /**
     * OllamaContainer asks Docker for every GPU when Docker has the NVIDIA
     * runtime. Without a usable GPU the container cannot start, so use the
     * CPU unless -Dollama.gpu=true.
     */
    static OllamaContainer cpuUnlessAsked(OllamaContainer ollama) {
        return Boolean.getBoolean("ollama.gpu") ? ollama
                : ollama.withCreateContainerCmdModifier(cmd -> cmd
                        .getHostConfig().withDeviceRequests(List.of()));
    }

    private static boolean imageExists(String image) {
        return !DockerClientFactory.lazyClient().listImagesCmd()
                .withReferenceFilter(image).exec().isEmpty();
    }
}
