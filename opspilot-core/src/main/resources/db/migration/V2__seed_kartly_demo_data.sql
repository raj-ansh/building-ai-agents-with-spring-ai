-- Demo data. All people, emails and orders are invented.
INSERT INTO customer (id, name, email) VALUES
    (1, 'Asha Rao',     'asha.rao@example.com'),
    (2, 'Daniel Ortiz', 'daniel.ortiz@example.com'),
    (3, 'Mei Lin',      'mei.lin@example.com');

INSERT INTO orders (id, customer_id, item_name, quantity, total, status,
                    carrier, placed_on, delivered_on) VALUES
    ('KRT-10482', 1, 'Table lamp',          1, 49.00, 'DELIVERED',
     'SwiftShip', '2026-10-28', '2026-11-03'),
    ('KRT-20931', 1, 'Cotton bedsheet set', 1, 35.50, 'PAID',
     NULL,        '2026-11-04', NULL),
    ('KRT-31107', 2, 'Ceramic dinner set',  1, 89.90, 'SHIPPED',
     'SwiftShip', '2026-11-01', NULL),
    ('KRT-31544', 2, 'Bath towel',          4, 31.60, 'DELIVERED',
     'ParcelGo',  '2026-10-20', '2026-10-24'),
    ('KRT-40216', 3, 'Wall clock',          1, 24.99, 'CANCELLED',
     NULL,        '2026-10-30', NULL),
    ('KRT-40388', 3, 'Storage basket',      2, 27.00, 'SHIPPED',
     'ParcelGo',  '2026-11-02', NULL);
