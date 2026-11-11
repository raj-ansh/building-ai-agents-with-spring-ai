-- A tool call that waits for the customer's yes.
CREATE TABLE pending_tool_call (
    id          UUID         PRIMARY KEY,
    customer_id BIGINT       NOT NULL
        REFERENCES customer (id) ON DELETE CASCADE,
    tool_name   VARCHAR(100) NOT NULL,
    arguments   TEXT         NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL
);
