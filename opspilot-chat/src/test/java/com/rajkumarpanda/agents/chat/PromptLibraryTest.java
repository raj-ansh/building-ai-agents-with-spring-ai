package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

class PromptLibraryTest {

    private static PromptLibrary library(String version) {
        return new PromptLibrary(new DefaultResourceLoader(),
                new PromptProperties(version));
    }

    @Test
    void loadsTheConfiguredVersion() throws Exception {
        String v0 = library("v0").get(PromptLibrary.CUSTOMER_QUESTION)
                .getContentAsString(StandardCharsets.UTF_8);
        String v1 = library("v1").get(PromptLibrary.CUSTOMER_QUESTION)
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(v0).startsWith("Order facts from Kartly's database:");
        assertThat(v1).startsWith("<order_facts>");
    }

    @Test
    void anUnknownVersionFailsAtStartup() {
        assertThatThrownBy(() -> library("v9"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not found for version 'v9'");
    }
}
