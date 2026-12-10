-- Descuentos y propinas.
--
-- Descuento: solo lo da el administrador, a un plato o a toda la cuenta, en porcentaje (PORCENTAJE) o en un monto
-- fijo en soles (MONTO). Se guarda la regla (tipo y valor), no el monto: el monto se calcula siempre con lo que hay
-- en la cuenta, así no queda desactualizado si cambia la cantidad o se anula un plato. Al cobrar, el total
-- descontado queda fijo en pedidos.descuento_total (para la caja y los informes).
--
-- Propina: va aparte de la venta. No suma en el total de ventas ni en los informes de ventas, pero sí en la caja
-- (si se dejó en efectivo, está en el cajón). Tiene su propio método de pago.

ALTER TABLE pedido_items
    ADD COLUMN descuento_tipo VARCHAR(10) NULL,
    ADD COLUMN descuento_valor DECIMAL(10, 2) NULL,
    ADD COLUMN descuento_motivo VARCHAR(120) NULL,
    ADD COLUMN descuento_por VARCHAR(150) NULL;

ALTER TABLE pedidos
    ADD COLUMN descuento_tipo VARCHAR(10) NULL,
    ADD COLUMN descuento_valor DECIMAL(10, 2) NULL,
    ADD COLUMN descuento_motivo VARCHAR(120) NULL,
    ADD COLUMN descuento_por VARCHAR(150) NULL,
    ADD COLUMN descuento_total DECIMAL(10, 2) NOT NULL DEFAULT 0,
    ADD COLUMN propina DECIMAL(10, 2) NOT NULL DEFAULT 0,
    ADD COLUMN propina_metodo VARCHAR(20) NULL;

ALTER TABLE caja_turnos
    ADD COLUMN total_propinas DECIMAL(10, 2) NULL;
