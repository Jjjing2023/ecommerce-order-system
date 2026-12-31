CREATE TABLE payments(
  id UUID NOT NULL DEFAULT gen_random_uuid(),
  order_id UUID NOT NULL,
  amount NUMERIC(12, 2) NOT NULL,
  payment_token VARCHAR(50) NOT NULL,
  status VARCHAR(20) NOT NULL,
  failure_reason VARCHAR(200),
  version BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

  CONSTRAINT pk_payments PRIMARY KEY(id),
  CONSTRAINT uq_payments_order_id UNIQUE(order_id),
  CONSTRAINT chk_payments_status CHECK (status IN
  ('PENDING', 'SUCCEEDED', 'FAILED', 'UNKNOWN', 'REFUNDED', 'VOIDED')),
  CONSTRAINT chk_payments_amount_positive CHECK (amount > 0)
);