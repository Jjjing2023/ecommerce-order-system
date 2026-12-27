CREATE TABLE users(
  id UUID NOT NULL DEFAULT gen_random_uuid(),
  email VARCHAR(254) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
  address_encrypted TEXT,
  phone_encrypted TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),

  CONSTRAINT pk_users PRIMARY KEY(id),
  CONSTRAINT uq_users_email UNIQUE(email),
  CONSTRAINT chk_users_role CHECK (role IN ('CUSTOMER', 'ADMIN'))
);