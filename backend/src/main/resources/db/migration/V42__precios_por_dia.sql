-- Precio según el día: 7 precios separados por comas, de lunes a domingo ("10.00,10.00,10.00,10.00,10.00,12.00,12.00").
-- Vacío = el mismo precio (la columna precio) todos los días.
ALTER TABLE productos ADD COLUMN precios_dia VARCHAR(100) NULL;
