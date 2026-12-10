-- Clientes frecuentes: datos, historial de consumo y puntos.
--
-- Cada restaurante tiene sus clientes; se identifican por DNI (8 números), que no se puede repetir dentro del mismo
-- restaurante. Celular, correo, cumpleaños y notas (alergias, preferencias) son opcionales.
--
-- Puntos: el cliente gana puntos por lo que paga (por defecto 1 punto por cada S/ 10, sin contar la propina) y los
-- canjea como descuento al cobrar (por defecto cada punto vale S/ 0.10). Cada restaurante cambia esos valores en
-- programa_puntos; si no tiene fila, se usan los de por defecto. Cada cambio de puntos queda en
-- cliente_puntos_movimientos con el saldo que quedó, para poder explicar siempre de dónde salió el saldo.

CREATE TABLE clientes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    dni CHAR(8) NOT NULL,
    nombre VARCHAR(120) NOT NULL,
    celular VARCHAR(9) NULL,
    correo VARCHAR(150) NULL,
    cumpleanos DATE NULL,
    notas VARCHAR(300) NULL,
    puntos INT NOT NULL DEFAULT 0,
    creado_por VARCHAR(150) NOT NULL,
    creado_en DATETIME(6) NOT NULL,
    actualizado_en DATETIME(6) NOT NULL,
    UNIQUE KEY uk_clientes_restaurante_id (restaurante_id, id),
    UNIQUE KEY uk_clientes_dni (restaurante_id, dni),
    KEY ix_clientes_nombre (restaurante_id, nombre),
    CONSTRAINT fk_clientes_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE cliente_puntos_movimientos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    cliente_id BIGINT NOT NULL,
    -- GANADOS (al cobrar), CANJEADOS (al cobrar), AJUSTE (a mano, el administrador), ANULACION (se anuló la venta).
    tipo VARCHAR(20) NOT NULL,
    -- Con signo: positivo suma, negativo resta.
    puntos INT NOT NULL,
    -- El saldo del cliente después de este movimiento.
    saldo INT NOT NULL,
    pedido_id BIGINT NULL,
    numero_ticket INT NULL,
    motivo VARCHAR(200) NULL,
    registrado_por VARCHAR(150) NOT NULL,
    creado_en DATETIME(6) NOT NULL,
    KEY ix_puntos_cliente (restaurante_id, cliente_id, id),
    CONSTRAINT fk_puntos_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id),
    CONSTRAINT fk_puntos_cliente FOREIGN KEY (restaurante_id, cliente_id) REFERENCES clientes (restaurante_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE programa_puntos (
    restaurante_id BIGINT NOT NULL PRIMARY KEY,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    -- Cuántos soles hay que pagar para ganar 1 punto.
    soles_por_punto DECIMAL(10, 2) NOT NULL DEFAULT 10.00,
    -- Cuántos soles de descuento vale 1 punto al canjearlo.
    valor_punto DECIMAL(10, 2) NOT NULL DEFAULT 0.10,
    actualizado_en DATETIME(6) NOT NULL,
    CONSTRAINT fk_programa_puntos_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id),
    CONSTRAINT ck_programa_soles CHECK (soles_por_punto > 0),
    CONSTRAINT ck_programa_valor CHECK (valor_punto > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- La cuenta puede tener un cliente. Al cobrarla quedan fijos los puntos que ganó, los que canjeó y cuánto descontaron
-- (ese descuento también está sumado en descuento_total).
ALTER TABLE pedidos
    ADD COLUMN cliente_id BIGINT NULL,
    ADD COLUMN puntos_ganados INT NOT NULL DEFAULT 0,
    ADD COLUMN puntos_canjeados INT NOT NULL DEFAULT 0,
    ADD COLUMN descuento_puntos DECIMAL(10, 2) NOT NULL DEFAULT 0,
    ADD KEY ix_pedidos_cliente (restaurante_id, cliente_id),
    ADD CONSTRAINT fk_pedidos_cliente FOREIGN KEY (restaurante_id, cliente_id) REFERENCES clientes (restaurante_id, id);
