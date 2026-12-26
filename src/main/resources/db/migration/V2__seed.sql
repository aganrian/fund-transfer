-- Data DEMO. API key asli tidak disimpan, hanya hash SHA-256.
INSERT INTO customers (id, name, api_key_hash) VALUES
  (1, 'Budi', encode(sha256('demo-key-budi'::bytea), 'hex')),
  (2, 'Siti', encode(sha256('demo-key-siti'::bytea), 'hex'));
INSERT INTO accounts (customer_id, account_number, balance) VALUES
  (1, '1000000001', 1000000.00),
  (2, '2000000002', 500000.00);
SELECT setval('customers_id_seq', 2);
