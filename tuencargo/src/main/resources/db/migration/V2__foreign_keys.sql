-- Llaves foraneas hacia users, quotations y warehouse_rates.
-- Tambien adopta bases creadas por Hibernate antes de Flyway: si el contador
-- diario no existe, lo crea sin tocar los datos existentes.

ALTER TABLE quotations
    ADD CONSTRAINT fk_quotations_user FOREIGN KEY (user_id) REFERENCES users (id);

ALTER TABLE quotations
    ADD CONSTRAINT fk_quotations_rate FOREIGN KEY (rate_id) REFERENCES warehouse_rates (id);

ALTER TABLE purchase_orders
    ADD CONSTRAINT fk_purchase_orders_user FOREIGN KEY (user_id) REFERENCES users (id);

ALTER TABLE purchase_orders
    ADD CONSTRAINT fk_purchase_orders_quotation FOREIGN KEY (quotation_id) REFERENCES quotations (id);

ALTER TABLE notifications
    ADD CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id);

CREATE INDEX idx_quotations_user ON quotations (user_id);
CREATE INDEX idx_quotations_rate ON quotations (rate_id);
CREATE INDEX idx_purchase_orders_user ON purchase_orders (user_id);
CREATE INDEX idx_notifications_user ON notifications (user_id);

CREATE TABLE IF NOT EXISTS order_number_sequence (
    id BIGINT PRIMARY KEY,
    sequence_date DATE NOT NULL,
    last_value INTEGER NOT NULL
);

INSERT INTO order_number_sequence (id, sequence_date, last_value)
SELECT 1, DATE '1970-01-01', 0
WHERE NOT EXISTS (SELECT 1 FROM order_number_sequence WHERE id = 1);
