-- Pedidos para llevar y delivery: cuentas sin mesa.
--
-- tipo: MESA (lo de siempre), PARA_LLEVAR o DELIVERY. Los que no son de mesa no tienen mesa_id; como la columna
-- mesa_abierta_id solo vale con una mesa, no ocupan ninguna mesa del mapa.
-- numero_orden: el número para llamar el pedido ("N.° 12"); empieza en 1 cada día (hora de Lima), ver
-- contador_ordenes.
-- etapa: EN_PREPARACION, LISTO, EN_CAMINO (solo delivery, con repartidor) o ENTREGADO. Es aparte del estado de la
-- cuenta (ABIERTO, PAGADO...): un pedido puede cobrarse antes o al entregarse.
-- costo_envio: lo que cobra el delivery por el envío (se escribe en cada pedido); suma al total de la cuenta.
-- paga_con: si va a pagar en efectivo al recibir, con cuánto paga (para que el repartidor lleve el vuelto).

-- La clave foránea de la mesa se quita y se vuelve a poner para poder dejar la columna sin valor.
ALTER TABLE pedidos DROP FOREIGN KEY fk_pedidos_mesa;
ALTER TABLE pedidos MODIFY mesa_id BIGINT NULL;
ALTER TABLE pedidos
    ADD CONSTRAINT fk_pedidos_mesa FOREIGN KEY (restaurante_id, mesa_id) REFERENCES mesas (restaurante_id, id);

ALTER TABLE pedidos
    ADD COLUMN tipo VARCHAR(15) NOT NULL DEFAULT 'MESA',
    ADD COLUMN numero_orden INT NULL,
    ADD COLUMN etapa VARCHAR(20) NULL,
    ADD COLUMN contacto_nombre VARCHAR(120) NULL,
    ADD COLUMN contacto_telefono VARCHAR(15) NULL,
    ADD COLUMN direccion VARCHAR(200) NULL,
    ADD COLUMN referencia VARCHAR(200) NULL,
    ADD COLUMN costo_envio DECIMAL(10, 2) NOT NULL DEFAULT 0,
    ADD COLUMN paga_con DECIMAL(10, 2) NULL,
    ADD COLUMN repartidor VARCHAR(120) NULL,
    ADD COLUMN nota_entrega VARCHAR(200) NULL,
    ADD COLUMN listo_en DATETIME(6) NULL,
    ADD COLUMN en_camino_en DATETIME(6) NULL,
    ADD COLUMN entregado_en DATETIME(6) NULL,
    ADD KEY ix_pedidos_tipo (restaurante_id, tipo, estado);

-- El último número de orden que se dio cada día. Una fila por restaurante y día.
CREATE TABLE contador_ordenes (
    restaurante_id BIGINT NOT NULL,
    fecha DATE NOT NULL,
    ultimo INT NOT NULL,
    PRIMARY KEY (restaurante_id, fecha),
    CONSTRAINT fk_contador_ordenes_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
