CREATE TABLE paid_bill (
  pool_id uuid PRIMARY KEY REFERENCES pricing_quote(pool_id),
  total_paise bigint NOT NULL CHECK(total_paise >= 0),
  discount_paise bigint NOT NULL CHECK(discount_paise >= 0),
  fee_paise bigint NOT NULL CHECK(fee_paise >= 0),
  recorded_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE TABLE reimbursement (
  pool_id uuid NOT NULL REFERENCES paid_bill(pool_id),
  user_id uuid NOT NULL,
  due_paise bigint NOT NULL CHECK (due_paise >= 0),
  reported_at timestamptz,
  received_at timestamptz,
  PRIMARY KEY(pool_id,user_id),
  FOREIGN KEY(pool_id,user_id) REFERENCES quote_share(pool_id,user_id)
);
