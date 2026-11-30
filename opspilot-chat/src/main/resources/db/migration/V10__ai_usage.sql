-- Chapter 20: tokens per customer and day, for the daily budget.
CREATE TABLE ai_usage (
    customer_id BIGINT NOT NULL,
    usage_day   DATE   NOT NULL,
    tokens      BIGINT NOT NULL,
    PRIMARY KEY (customer_id, usage_day)
);
