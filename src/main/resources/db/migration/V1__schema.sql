CREATE TABLE customers (
  id            BIGSERIAL PRIMARY KEY,
  name          VARCHAR(100) NOT NULL,
  api_key_hash  CHAR(64) NOT NULL UNIQUE
);
CREATE TABLE accounts (
  id             BIGSERIAL PRIMARY KEY,
  customer_id    BIGINT NOT NULL REFERENCES customers(id),
  account_number VARCHAR(20) NOT NULL UNIQUE,
  balance        NUMERIC(19,2) NOT NULL CHECK (balance >= 0)
);
CREATE TABLE transfers (
  id                BIGSERIAL PRIMARY KEY,
  source_account_id BIGINT NOT NULL REFERENCES accounts(id),
  target_account_id BIGINT NOT NULL REFERENCES accounts(id),
  amount            NUMERIC(19,2) NOT NULL CHECK (amount > 0),
  note              VARCHAR(140),
  created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (source_account_id <> target_account_id)
);
CREATE TABLE ledger_entries (
  id            BIGSERIAL PRIMARY KEY,
  transfer_id   BIGINT NOT NULL REFERENCES transfers(id),
  account_id    BIGINT NOT NULL REFERENCES accounts(id),
  amount        NUMERIC(19,2) NOT NULL,
  balance_after NUMERIC(19,2) NOT NULL,
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE idempotency_keys (
  customer_id     BIGINT NOT NULL REFERENCES customers(id),
  idempotency_key VARCHAR(64) NOT NULL,
  request_hash    CHAR(64) NOT NULL,
  transfer_id     BIGINT REFERENCES transfers(id),
  created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (customer_id, idempotency_key)
);

CREATE FUNCTION reject_ledger_change() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'ledger_entries bersifat append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER ledger_append_only BEFORE UPDATE OR DELETE ON ledger_entries
  FOR EACH ROW EXECUTE FUNCTION reject_ledger_change();
