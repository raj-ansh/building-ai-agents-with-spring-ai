package com.rajkumarpanda.agents.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ConversationIdsTest {

    @Test
    void theSameClientIdMeansDifferentMemoryPerCustomer() {
        String id = ConversationIds.newConversation();

        assertThat(ConversationIds.memoryId(1L, id))
                .isNotEqualTo(ConversationIds.memoryId(2L, id));
    }

    @Test
    void aClientCannotSmuggleInAnotherPrefix() {
        assertThatThrownBy(() -> ConversationIds.memoryId(2L,
                "x:customer-1:0000"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theIdIsTooLongForSpringAisDefaultColumn() {
        String id = ConversationIds.memoryId(1L,
                ConversationIds.newConversation());

        assertThat(id.length()).isGreaterThan(36).isLessThanOrEqualTo(100);
    }
}
