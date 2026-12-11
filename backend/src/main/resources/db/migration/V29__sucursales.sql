-- Varias sucursales (Mejora 12). Cada sucursal es un restaurante con su propio plan, su subdominio, su personal, su
-- carta, su caja y su inventario; queda vinculada a la sucursal principal con sucursal_de (la principal no tiene
-- sucursal_de). Así una sucursal nunca es "sucursal de una sucursal": siempre apunta a la principal.

ALTER TABLE restaurantes
    ADD COLUMN sucursal_de BIGINT NULL,
    ADD KEY ix_restaurantes_sucursal_de (sucursal_de),
    ADD CONSTRAINT fk_restaurantes_sucursal_de FOREIGN KEY (sucursal_de) REFERENCES restaurantes (id);

-- Un administrador con esta marca entra con su misma cuenta a todas las sucursales del grupo (el dueño). Los demás,
-- solo a su sucursal.
ALTER TABLE usuarios
    ADD COLUMN todas_las_sucursales BOOLEAN NOT NULL DEFAULT FALSE;

-- Clientes frecuentes compartidos: los clientes y el programa de puntos de un grupo se guardan con el id de la
-- principal, y una cuenta o una reserva de otra sucursal los puede usar. Por eso las claves foráneas que exigían el
-- mismo restaurante pasan a pedir solo que el cliente exista (el backend revisa que sea del mismo grupo).
ALTER TABLE pedidos DROP FOREIGN KEY fk_pedidos_cliente;
ALTER TABLE pedidos ADD CONSTRAINT fk_pedidos_cliente_id FOREIGN KEY (cliente_id) REFERENCES clientes (id);

ALTER TABLE reservas DROP FOREIGN KEY fk_reservas_cliente;
ALTER TABLE reservas ADD CONSTRAINT fk_reservas_cliente_id FOREIGN KEY (cliente_id) REFERENCES clientes (id);

-- En qué sucursal pasó cada movimiento de puntos (los de antes, en el mismo restaurante del cliente).
ALTER TABLE cliente_puntos_movimientos
    ADD COLUMN sucursal_id BIGINT NULL,
    ADD CONSTRAINT fk_puntos_sucursal FOREIGN KEY (sucursal_id) REFERENCES restaurantes (id);

UPDATE cliente_puntos_movimientos SET sucursal_id = restaurante_id;
