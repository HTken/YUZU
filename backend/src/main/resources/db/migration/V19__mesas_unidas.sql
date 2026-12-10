-- Juntar mesas: una cuenta abierta puede ocupar más de una mesa (por ejemplo, un grupo grande que une la Mesa 1 y
-- la Mesa 2). La mesa principal sigue siendo pedidos.mesa_id; aquí van las demás.
--
-- Una fila solo existe mientras la cuenta está abierta: al cobrarla, anularla o separar la mesa, la fila se borra y la
-- mesa vuelve a quedar libre. La clave única no deja unir una mesa a dos cuentas a la vez.
--
-- Una cuenta que se juntó con otra (sus platos pasaron a la otra cuenta) queda con estado 'UNIDA': no es venta ni
-- anulación, y deja libre su mesa (la columna mesa_abierta_id de pedidos solo vale para 'ABIERTO').

CREATE TABLE pedido_mesas_unidas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    pedido_id BIGINT NOT NULL,
    mesa_id BIGINT NOT NULL,
    unida_en DATETIME(6) NOT NULL,
    UNIQUE KEY uk_mesas_unidas_mesa (restaurante_id, mesa_id),
    KEY ix_mesas_unidas_pedido (restaurante_id, pedido_id),
    CONSTRAINT fk_mesas_unidas_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id),
    CONSTRAINT fk_mesas_unidas_pedido FOREIGN KEY (restaurante_id, pedido_id) REFERENCES pedidos (restaurante_id, id),
    CONSTRAINT fk_mesas_unidas_mesa FOREIGN KEY (restaurante_id, mesa_id) REFERENCES mesas (restaurante_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
