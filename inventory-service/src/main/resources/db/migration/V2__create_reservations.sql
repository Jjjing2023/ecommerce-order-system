CREATE TABLE reservations(
  id UUID NOT NULL DEFAULT gen_random_uuid(),
  order_id UUID NOT NULL,
  status VARCHAR(20) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

  CONSTRAINT pk_reservations PRIMARY KEY(id),
  CONSTRAINT uq_reservations_order_id UNIQUE(order_id),
  CONSTRAINT chk_reservations_status CHECK (status IN ('RESERVED', 'CONFIRMED', 'RELEASED'))
);

CREATE TABLE reservation_items(
  reservation_id UUID NOT NULL,
  product_id UUID NOT NULL,
  qty INTEGER NOT NULL,
  unit_price NUMERIC(12,2) NOT NULL,

  CONSTRAINT pk_reservation_items PRIMARY KEY(reservation_id, product_id),
  CONSTRAINT chk_reservation_items_qty_positive CHECK (qty > 0),
  CONSTRAINT chk_reservation_items_unit_price_non_negative CHECK (unit_price >= 0),
  CONSTRAINT fk_reservation_items_reservation FOREIGN KEY (reservation_id) REFERENCES reservations(id),
  CONSTRAINT fk_reservation_items_product FOREIGN KEY (product_id) REFERENCES products(id)
);
