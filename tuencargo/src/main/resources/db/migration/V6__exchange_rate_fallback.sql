-- Ultima TRM valida conocida, usada como respaldo si la fuente externa falla.

CREATE TABLE exchange_rates (
    id INT PRIMARY KEY,
    usd_cop NUMERIC(12, 2) NOT NULL,
    updated_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
