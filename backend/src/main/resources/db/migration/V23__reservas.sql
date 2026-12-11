-- Reservas de mesas (Mejora 6).
--
-- Una reserva es para un día y hora (fecha_hora en UTC, como todas las fechas; Lima es UTC-5) y un número de personas,
-- a nombre de alguien (con teléfono y, si es cliente frecuente, su cliente_id). La mesa es opcional: se puede dejar
-- elegida una o varias (reserva_mesas, en orden: la primera es la principal) o asignarla cuando llegue el cliente.
--
-- Estados guardados: PENDIENTE, LLEGO (se sentó: pedido_id es la cuenta que se abrió), CANCELADA y NO_LLEGO (marcado
-- a mano). Una reserva PENDIENTE cuya hora pasó hace más de 15 minutos se muestra como "No llegó" sin cambiar la fila
-- (ver ReglasReservas): así no hace falta ninguna tarea programada.

CREATE TABLE reservas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    fecha_hora DATETIME(6) NOT NULL,
    personas INT NOT NULL,
    nombre VARCHAR(100) NOT NULL,
    telefono VARCHAR(12) NULL,
    cliente_id BIGINT NULL,
    nota VARCHAR(200) NULL,
    estado VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE',
    pedido_id BIGINT NULL,
    llego_en DATETIME(6) NULL,
    creada_por VARCHAR(150) NOT NULL,
    creada_en DATETIME(6) NOT NULL,
    actualizada_por VARCHAR(150) NULL,
    actualizada_en DATETIME(6) NULL,
    UNIQUE KEY uk_reservas_restaurante_id (restaurante_id, id),
    KEY ix_reservas_fecha (restaurante_id, fecha_hora),
    CONSTRAINT fk_reservas_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id),
    CONSTRAINT fk_reservas_cliente FOREIGN KEY (restaurante_id, cliente_id) REFERENCES clientes (restaurante_id, id),
    CONSTRAINT fk_reservas_pedido FOREIGN KEY (restaurante_id, pedido_id) REFERENCES pedidos (restaurante_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE reserva_mesas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    reserva_id BIGINT NOT NULL,
    mesa_id BIGINT NOT NULL,
    -- 0 = la mesa principal (donde se abre la cuenta al llegar); las demás se juntan a ella.
    orden INT NOT NULL,
    UNIQUE KEY uk_reserva_mesas (reserva_id, mesa_id),
    KEY ix_reserva_mesas_mesa (restaurante_id, mesa_id),
    CONSTRAINT fk_reserva_mesas_reserva FOREIGN KEY (restaurante_id, reserva_id) REFERENCES reservas (restaurante_id, id)
        ON DELETE CASCADE,
    CONSTRAINT fk_reserva_mesas_mesa FOREIGN KEY (restaurante_id, mesa_id) REFERENCES mesas (restaurante_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
