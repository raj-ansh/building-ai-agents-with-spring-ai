package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.toolsearch.ToolSearchToolCallingAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.toolsearch.index.lucene.LuceneToolIndex;

/** 30 tools registered, but the model only sees what it searches for. */
class ToolSearchTest {

    private final ScriptedChatModel model = new ScriptedChatModel();

    private final ChatClient chatClient = ChatClient.builder(model)
            .defaultAdvisors(ToolSearchToolCallingAdvisor.builder()
                    .toolIndex(new LuceneToolIndex())
                    .maxResults(3)
                    .build())
            .defaultTools(ToolCatalog.tools().toArray())
            .build();

    @Test
    void theModelDiscoversToolsOnDemand() {
        model.script(
                toolCall("toolSearchTool", "{\"query\": \"gift card\"}"),
                toolCall("getGiftCard", "{}"),
                text("Your gift card is fine."));

        String answer = chatClient.prompt("How is my gift card?")
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, "demo-1"))
                .call()
                .content();

        assertThat(answer).isEqualTo("Your gift card is fine.");
        // First request: one search tool instead of 30 definitions.
        assertThat(toolsIn(model.prompts.get(0)))
                .containsExactly("toolSearchTool");
        // Second request: the search tool plus the tools it found.
        assertThat(toolsIn(model.prompts.get(1)))
                .contains("toolSearchTool", "getGiftCard")
                .hasSizeLessThanOrEqualTo(4);
    }

    static final String ZERO_RESULTS = """
            {"query": "gift card", "maxResults": 0}""";

    @Test
    void aZeroFromTheModelBreaksThePlainLuceneIndex() {
        model.script(toolCall("toolSearchTool", ZERO_RESULTS), text("Hm."));

        assertThatThrownBy(() -> chatClient.prompt("How is my gift card?")
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, "demo-2"))
                .call()
                .content())
                .rootCause().hasMessageContaining("numHits");
    }

    @Test
    void theSafeIndexIgnoresTheZero() {
        ChatClient safe = ChatClient.builder(model)
                .defaultAdvisors(ToolSearchToolCallingAdvisor.builder()
                        .toolIndex(new SafeToolIndex(new LuceneToolIndex(), 3))
                        .build())
                .defaultTools(ToolCatalog.tools().toArray())
                .build();
        model.script(toolCall("toolSearchTool", ZERO_RESULTS),
                text("Found it."));

        String answer = safe.prompt("How is my gift card?")
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, "demo-3"))
                .call()
                .content();

        assertThat(answer).isEqualTo("Found it.");
    }

    private static List<String> toolsIn(Prompt prompt) {
        var options = (ToolCallingChatOptions) prompt.getOptions();
        return options.getToolCallbacks().stream()
                .map(tool -> tool.getToolDefinition().name())
                .toList();
    }
}
