-- Carta digital con QR (Mejora 7).
--
-- Cada mesa tiene su código QR (codigo_qr): un texto al azar, imposible de adivinar, que va en el enlace de la carta
-- (https://<restaurante>.yuzusato.com/carta/<codigo>). Con él, el comensal ve la carta y puede llamar al mozo o pedir
-- la cuenta desde esa mesa, sin iniciar sesión. Las mesas que ya existían reciben su código al arrancar el backend
-- (CodigosQrIniciales), con un generador seguro de Java. Si un código se filtra, el administrador lo cambia y el QR
-- impreso deja de servir.
ALTER TABLE mesas
    ADD COLUMN codigo_qr VARCHAR(24) NULL,
    ADD UNIQUE KEY uk_mesas_codigo_qr (codigo_qr);

-- La foto de cada plato (opcional), ya achicada a 900 px como máximo y en JPG. "clave" es al azar y cambia con cada
-- foto nueva: va en el enlace público de la foto (/api/fotos/<clave>), así el navegador la guarda sin peligro de
-- mostrar una foto vieja.
CREATE TABLE producto_fotos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    producto_id BIGINT NOT NULL,
    clave CHAR(32) NOT NULL,
    tipo VARCHAR(30) NOT NULL,
    datos MEDIUMBLOB NOT NULL,
    ancho INT NOT NULL,
    alto INT NOT NULL,
    actualizado_en DATETIME(6) NOT NULL,
    UNIQUE KEY uk_producto_fotos_producto (producto_id),
    UNIQUE KEY uk_producto_fotos_clave (clave),
    CONSTRAINT fk_producto_fotos_producto FOREIGN KEY (restaurante_id, producto_id) REFERENCES productos (restaurante_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- "Llamar al mozo" (MOZO) y "Pedir la cuenta" (CUENTA) desde la carta de una mesa. Queda pendiente hasta que alguien
-- del local toca "Voy" (atendida_en). ultimo_aviso_en: si el comensal vuelve a tocar el botón después de un rato, se
-- avisa otra vez sin crear otra fila.
CREATE TABLE llamadas_mesa (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    mesa_id BIGINT NOT NULL,
    tipo VARCHAR(10) NOT NULL,
    creada_en DATETIME(6) NOT NULL,
    ultimo_aviso_en DATETIME(6) NOT NULL,
    atendida_en DATETIME(6) NULL,
    atendida_por VARCHAR(150) NULL,
    KEY ix_llamadas_pendientes (restaurante_id, atendida_en),
    KEY ix_llamadas_mesa (restaurante_id, mesa_id, creada_en),
    CONSTRAINT fk_llamadas_mesa FOREIGN KEY (restaurante_id, mesa_id) REFERENCES mesas (restaurante_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
