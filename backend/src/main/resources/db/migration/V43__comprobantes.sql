-- Boletas, facturas y notas de crédito elegidas al cobrar. YUZU todavía no está conectado a SUNAT: son registros
-- internos. La nota de venta es el ticket de siempre y no se guarda aquí.
CREATE TABLE comprobantes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    pedido_id BIGINT NOT NULL,
    tipo VARCHAR(12) NOT NULL,              -- BOLETA, FACTURA o NOTA_CREDITO
    serie VARCHAR(4) NOT NULL,              -- B001, F001, BC01, FC01
    numero INT NOT NULL,
    cliente_documento VARCHAR(11) NULL,     -- DNI o RUC
    cliente_nombre VARCHAR(150) NULL,
    cliente_direccion VARCHAR(200) NULL,
    total DECIMAL(10, 2) NOT NULL,
    emitido_en DATETIME(6) NOT NULL,
    anula_id BIGINT NULL,                   -- la boleta o factura que anula una nota de crédito
    UNIQUE KEY uk_comprobantes_numero (restaurante_id, serie, numero),
    UNIQUE KEY uk_comprobantes_venta (pedido_id, tipo),
    KEY ix_comprobantes_fecha (restaurante_id, emitido_en),
    KEY ix_comprobantes_documento (restaurante_id, cliente_documento),
    CONSTRAINT fk_comprobantes_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id),
    CONSTRAINT fk_comprobantes_pedido FOREIGN KEY (pedido_id) REFERENCES pedidos (id),
    CONSTRAINT fk_comprobantes_anula FOREIGN KEY (anula_id) REFERENCES comprobantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
