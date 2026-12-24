CREATE TABLE products(
  id UUID NOT NULL DEFAULT gen_random_uuid(),
  name VARCHAR(200) NOT NULL,
  price NUMERIC(12,2) NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  available_qty INTEGER NOT NULL DEFAULT 0,
  reserved_qty INTEGER NOT NULL DEFAULT 0,
  version BIGINT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

  CONSTRAINT pk_products PRIMARY KEY(id),
  CONSTRAINT chk_products_price_non_negative CHECK (price >=0),
  CONSTRAINT chk_products_available_qty_non_negative CHECK (available_qty >=0),
  CONSTRAINT chk_products_reserved_qty_non_negative CHECK (reserved_qty >=0)
);