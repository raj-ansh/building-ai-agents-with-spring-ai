-- Kartly: a fictional online home-goods shop.
CREATE TABLE customer (
    id          BIGINT PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    email       VARCHAR(200) NOT NULL UNIQUE
);

CREATE TABLE orders (
    id           VARCHAR(20) PRIMARY KEY,          -- e.g. KRT-10482
    customer_id  BIGINT NOT NULL REFERENCES customer (id),
    item_name    VARCHAR(200) NOT NULL,
    quantity     INT NOT NULL CHECK (quantity > 0),
    total        NUMERIC(10, 2) NOT NULL,
    status       VARCHAR(20) NOT NULL,
    carrier      VARCHAR(50),
    placed_on    DATE NOT NULL,
    delivered_on DATE
);

CREATE TABLE refund (
    id           BIGSERIAL PRIMARY KEY,
    order_id     VARCHAR(20) NOT NULL REFERENCES orders (id),
    amount       NUMERIC(10, 2) NOT NULL,
    reason       VARCHAR(500) NOT NULL,
    status       VARCHAR(20) NOT NULL,
    requested_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX orders_customer_idx ON orders (customer_id);
CREATE INDEX refund_order_idx ON refund (order_id);
