-- A refund request needs a staff decision.
ALTER TABLE refund ADD COLUMN decided_by VARCHAR(100);
ALTER TABLE refund ADD COLUMN decided_at TIMESTAMP WITH TIME ZONE;

-- At most one open refund per order. The database is the last line of
-- defence if an agent, a retry or a double click asks twice.
CREATE UNIQUE INDEX refund_one_open_per_order
    ON refund (order_id)
    WHERE status IN ('PENDING', 'APPROVED');
