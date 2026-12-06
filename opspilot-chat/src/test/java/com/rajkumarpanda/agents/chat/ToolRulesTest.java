package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Chapter 24: a rule from CLAUDE.md, as a test. Every tool the agent can
 * call is either read-only or acting, never both and never neither, so
 * a new tool cannot slip past Chapter 23's shadow runs and inventory.
 */
@SpringBootTest(properties = { "spring.ai.model.embedding=none",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@Import(PostgresTestContainer.class)
class ToolRulesTest {

    @MockitoBean
    EmbeddingModel embeddings;

    @Autowired
    ConversationService conversations;

    @Test
    void everyToolIsEitherReadOnlyOrActing() {
        List<String> tools = conversations.toolDefinitions().stream()
                .map(ToolDefinition::name).toList();

        Set<String> both = new HashSet<>(ConversationService.ACTING_TOOLS);
        both.retainAll(ConversationService.READ_ONLY_TOOLS);
        assertThat(both).as("tools in both lists").isEmpty();
        assertThat(tools).as("tools in neither list").allMatch(name ->
                ConversationService.ACTING_TOOLS.contains(name)
                        || ConversationService.READ_ONLY_TOOLS.contains(name));
    }
}
