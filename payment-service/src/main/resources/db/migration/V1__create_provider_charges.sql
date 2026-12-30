CREATE TABLE provider_charges(
  idempotency_key VARCHAR(100) NOT NULL,
  amount NUMERIC(12, 2) NOT NULL,
  payment_token VARCHAR(50) NOT NULL,
  status VARCHAR(20) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_provider_charges PRIMARY KEY(idempotency_key),
  CONSTRAINT chk_provider_charges_status CHECK (status IN ('SUCCEEDED', 'DECLINED', 'PENDING', 'REFUNDED')),
  CONSTRAINT chk_provider_charges_amount_positive CHECK (amount > 0)
);