-- Spring AI's own schema for PostgreSQL, with one change: its
-- conversation_id is VARCHAR(36), too short for customer-1:<uuid>.
CREATE TABLE spring_ai_chat_memory (
    conversation_id VARCHAR(100) NOT NULL,
    content         TEXT         NOT NULL,
    type            VARCHAR(10)  NOT NULL
        CHECK (type IN ('USER', 'ASSISTANT', 'SYSTEM', 'TOOL')),
    "timestamp"     TIMESTAMP    NOT NULL,
    sequence_id     BIGINT       NOT NULL
);

CREATE INDEX spring_ai_chat_memory_conversation_sequence_idx
    ON spring_ai_chat_memory (conversation_id, sequence_id);
