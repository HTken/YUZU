-- Historial de cada restaurante para las métricas de YUZU (Mejora 11): cuándo se suspendió (una "baja", por no pagar o
-- porque la consola lo suspendió) y cuándo se recuperó (pagó o lo reactivaron). Las altas no hacen falta aquí: salen de
-- restaurantes.creado_en.
--
-- Antes no se guardaba: para los que hoy están suspendidos, la baja se pone en la fecha en que se habrían suspendido
-- solos (el día después de los 3 días de gracia, a las 00:00 de Lima = 05:00 UTC; o ahora si eso es futuro), marcada
-- como aproximada.

CREATE TABLE restaurante_eventos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    -- SUSPENDIDO (baja) o REACTIVADO (recuperado).
    tipo VARCHAR(20) NOT NULL,
    -- Por qué: "No pagó a tiempo", "Lo suspendió superadmin", "Pagó con Yape"...
    detalle VARCHAR(150) NULL,
    ocurrido_en DATETIME(6) NOT NULL,
    aproximado BOOLEAN NOT NULL DEFAULT FALSE,
    KEY ix_restaurante_eventos_tipo (tipo, ocurrido_en),
    KEY ix_restaurante_eventos_restaurante (restaurante_id, ocurrido_en),
    CONSTRAINT fk_restaurante_eventos_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO restaurante_eventos (restaurante_id, tipo, detalle, ocurrido_en, aproximado)
SELECT id, 'SUSPENDIDO', 'Fecha aproximada (antes no se guardaba)',
       LEAST(GREATEST(TIMESTAMP(DATE_ADD(vence_en, INTERVAL 4 DAY), '05:00:00'), creado_en), UTC_TIMESTAMP(6)), TRUE
FROM restaurantes
WHERE estado = 'SUSPENDIDO';
