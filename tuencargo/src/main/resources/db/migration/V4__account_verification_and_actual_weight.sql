-- Activacion de cuentas por enlace y registro del peso real en bodega.

ALTER TABLE users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN verification_token_hash VARCHAR(64);
ALTER TABLE users ADD COLUMN verification_token_expires_at TIMESTAMP(6) WITH TIME ZONE;

-- Las cuentas anteriores a esta version se consideran verificadas.
UPDATE users SET email_verified = TRUE;

CREATE UNIQUE INDEX uq_users_verification_token ON users (verification_token_hash);

ALTER TABLE purchase_orders ADD COLUMN estimated_weight_lb NUMERIC(10, 3);
ALTER TABLE purchase_orders ADD COLUMN actual_weight_lb NUMERIC(10, 3);
