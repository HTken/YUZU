-- Soporte de YUZU: desde la consola se puede entrar al sistema de un cliente sin usar la contraseña de nadie.
-- Cada restaurante al que se entra tiene una cuenta escondida ("Soporte YUZU"): no inicia sesión con contraseña, no
-- aparece en sus usuarios y no cuenta para el límite del plan. Sirve para que lo hecho en soporte quede a su nombre.
ALTER TABLE usuarios
    ADD COLUMN soporte BOOLEAN NOT NULL DEFAULT FALSE;

-- Cada entrada de soporte: quién, a qué restaurante y cuándo. El código es de un solo uso y dura 2 minutos; solo se
-- guarda su huella (SHA-256).
CREATE TABLE accesos_soporte (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    administrador_id BIGINT NOT NULL,
    codigo_hash CHAR(64) NOT NULL,
    creado_en DATETIME(6) NOT NULL,
    vence_en DATETIME(6) NOT NULL,
    entrado_en DATETIME(6) NULL,
    CONSTRAINT uk_accesos_soporte_codigo UNIQUE (codigo_hash),
    CONSTRAINT fk_accesos_soporte_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id),
    CONSTRAINT fk_accesos_soporte_administrador FOREIGN KEY (administrador_id) REFERENCES administradores_plataforma (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE INDEX ix_accesos_soporte_entrado ON accesos_soporte (entrado_en);
