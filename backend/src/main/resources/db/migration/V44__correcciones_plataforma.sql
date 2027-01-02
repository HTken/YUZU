-- Correcciones desde la consola: un pago registrado a mano se puede corregir o anular (nunca se borra), cada cambio
-- queda anotado, y cada restaurante puede tener el WhatsApp de su dueño para enviarle la constancia de pago.
ALTER TABLE restaurantes ADD COLUMN whatsapp VARCHAR(15) NULL;

ALTER TABLE pagos
    ADD COLUMN anulado_en DATETIME(6) NULL,
    ADD COLUMN anulado_por VARCHAR(60) NULL,
    ADD COLUMN motivo_anulacion VARCHAR(200) NULL,
    ADD COLUMN referencia_anulada VARCHAR(100) NULL, -- al anular, el número de operación queda libre para usarse bien
    ADD COLUMN corregido_en DATETIME(6) NULL,
    ADD COLUMN corregido_por VARCHAR(60) NULL;

CREATE TABLE cambios_consola (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    detalle VARCHAR(300) NOT NULL,
    hecho_por VARCHAR(60) NOT NULL,
    creado_en DATETIME(6) NOT NULL,
    KEY ix_cambios_restaurante (restaurante_id, id),
    CONSTRAINT fk_cambios_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
