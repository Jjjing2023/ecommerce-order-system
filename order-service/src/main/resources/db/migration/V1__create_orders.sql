CREATE TABLE orders(
  id UUID NOT NULL DEFAULT gen_random_uuid(),
  customer_id UUID NOT NULL,
  idempotency_key VARCHAR(100) NOT NULL,
  status VARCHAR(20) NOT NULL,
  total_amount NUMERIC(12, 2),
  payment_deadline TIMESTAMPTZ,
  version BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

  CONSTRAINT pk_orders PRIMARY KEY(id),
  CONSTRAINT uq_orders_customer_idempotency_key UNIQUE(customer_id, idempotency_key),
  CONSTRAINT chk_orders_status CHECK (status IN
  ('CREATED', 'PAYMENT_PENDING', 'COMPLETED', 'REJECTED','CANCELLED', 'REFUND_PENDING', 'REFUNDED')),
  CONSTRAINT chk_orders_total_amount_non_negative CHECK(total_amount >= 0)
);

CREATE TABLE order_items(
  order_id UUID NOT NULL,
  product_id UUID NOT NULL,
  qty INTEGER NOT NULL,
  unit_price NUMERIC(12, 2),

  CONSTRAINT pk_order_items PRIMARY KEY(order_id, product_id),
  CONSTRAINT chk_order_items_qty_positive CHECK (qty > 0),
  CONSTRAINT chk_order_items_unit_price_non_negative CHECK (unit_price >= 0),
  CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES orders(id)
);

CREATE TABLE order_status_history(
  id UUID NOT NULL DEFAULT gen_random_uuid(),
  order_id UUID NOT NULL,
  from_status VARCHAR(20),
  to_status VARCHAR(20) NOT NULL,
  reason VARCHAR(200),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),

  CONSTRAINT pk_order_status_history PRIMARY KEY(id),
  CONSTRAINT fk_order_status_history_order FOREIGN KEY (order_id) REFERENCES orders(id)
);

CREATE INDEX idx_order_status_history_order_id ON order_status_history(order_id);
