-- Proveedores y compras (Mejora 8).
--
-- Se registra lo que llegó de un proveedor (compra directa, con su factura, boleta o guía): cada línea es un insumo
-- con su cantidad y lo que costó, y al registrarla el stock de esos insumos sube (un movimiento ENTRADA en
-- inventario_movimientos con compra_id). La compra se paga al contado o queda a crédito con fecha de vencimiento, y se
-- va pagando con abonos (pagos_proveedor). Un pago en efectivo puede salir de la caja abierta: queda como egreso en
-- caja_movimientos (caja_movimiento_id). Nada se borra: una compra o un pago equivocado se anula (con motivo).

CREATE TABLE proveedores (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    nombre VARCHAR(120) NOT NULL,
    ruc CHAR(11) NULL,
    contacto VARCHAR(100) NULL,
    telefono VARCHAR(20) NULL,
    correo VARCHAR(150) NULL,
    direccion VARCHAR(200) NULL,
    -- Cuántos días de crédito da normalmente (para proponer la fecha de vencimiento de cada compra).
    dias_credito INT NULL,
    notas VARCHAR(300) NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en DATETIME(6) NOT NULL,
    actualizado_en DATETIME(6) NOT NULL,
    UNIQUE KEY uk_proveedores_restaurante_id (restaurante_id, id),
    UNIQUE KEY uk_proveedores_nombre (restaurante_id, nombre),
    CONSTRAINT fk_proveedores_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE compras (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    proveedor_id BIGINT NOT NULL,
    -- El día de la compra (de Lima), el que dice el comprobante.
    fecha DATE NOT NULL,
    -- FACTURA, BOLETA, GUIA o NINGUNO.
    tipo_comprobante VARCHAR(10) NOT NULL,
    numero_comprobante VARCHAR(30) NULL,
    -- CONTADO (se pagó al registrarla) o CREDITO (se paga después, hasta vence_en).
    condicion VARCHAR(10) NOT NULL,
    vence_en DATE NULL,
    total DECIMAL(12,2) NOT NULL,
    -- La suma de sus pagos vigentes (no anulados).
    pagado DECIMAL(12,2) NOT NULL DEFAULT 0,
    -- REGISTRADA o ANULADA.
    estado VARCHAR(10) NOT NULL DEFAULT 'REGISTRADA',
    nota VARCHAR(200) NULL,
    registrada_por VARCHAR(150) NOT NULL,
    registrada_en DATETIME(6) NOT NULL,
    anulada_por VARCHAR(150) NULL,
    anulada_en DATETIME(6) NULL,
    motivo_anulacion VARCHAR(200) NULL,
    UNIQUE KEY uk_compras_restaurante_id (restaurante_id, id),
    -- El mismo comprobante de un proveedor no se registra dos veces (sin número, no se revisa).
    UNIQUE KEY uk_compras_comprobante (restaurante_id, proveedor_id, tipo_comprobante, numero_comprobante),
    KEY ix_compras_fecha (restaurante_id, fecha),
    CONSTRAINT fk_compras_proveedor FOREIGN KEY (restaurante_id, proveedor_id) REFERENCES proveedores (restaurante_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE compra_lineas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    compra_id BIGINT NOT NULL,
    insumo_id BIGINT NOT NULL,
    cantidad DECIMAL(12,3) NOT NULL,
    costo_total DECIMAL(10,2) NOT NULL,
    KEY ix_compra_lineas_compra (restaurante_id, compra_id),
    KEY ix_compra_lineas_insumo (restaurante_id, insumo_id),
    CONSTRAINT fk_compra_lineas_compra FOREIGN KEY (restaurante_id, compra_id) REFERENCES compras (restaurante_id, id),
    CONSTRAINT fk_compra_lineas_insumo FOREIGN KEY (restaurante_id, insumo_id) REFERENCES insumos (restaurante_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE pagos_proveedor (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    compra_id BIGINT NOT NULL,
    monto DECIMAL(12,2) NOT NULL,
    -- EFECTIVO, TRANSFERENCIA, YAPE, PLIN o TARJETA.
    metodo VARCHAR(20) NOT NULL,
    -- Si salió de la caja abierta (solo en efectivo): el egreso que quedó en la caja.
    de_caja BOOLEAN NOT NULL DEFAULT FALSE,
    caja_movimiento_id BIGINT NULL,
    nota VARCHAR(150) NULL,
    registrado_por VARCHAR(150) NOT NULL,
    registrado_en DATETIME(6) NOT NULL,
    anulado BOOLEAN NOT NULL DEFAULT FALSE,
    anulado_por VARCHAR(150) NULL,
    anulado_en DATETIME(6) NULL,
    KEY ix_pagos_proveedor_compra (restaurante_id, compra_id),
    CONSTRAINT fk_pagos_proveedor_compra FOREIGN KEY (restaurante_id, compra_id) REFERENCES compras (restaurante_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- De qué compra salió una entrada (o su reversa, si la compra se anuló).
ALTER TABLE inventario_movimientos ADD COLUMN compra_id BIGINT NULL;
