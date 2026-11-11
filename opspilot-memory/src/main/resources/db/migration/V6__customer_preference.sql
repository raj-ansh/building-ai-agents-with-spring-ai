-- Long-term memory: one row per customer and allowed key.
CREATE TABLE customer_preference (
    customer_id BIGINT      NOT NULL
        REFERENCES customer (id) ON DELETE CASCADE,
    pref_key    VARCHAR(40) NOT NULL,
    pref_value  VARCHAR(40) NOT NULL,
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    PRIMARY KEY (customer_id, pref_key)
);
