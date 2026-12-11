-- Códigos de respaldo para la verificación en dos pasos (Mejora 9).
--
-- Al activar el 2FA se entregan 10 códigos de un solo uso (para entrar si se pierde el celular). Solo se guarda su
-- huella (SHA-256), nunca el código en sí: el código se muestra una sola vez. Cada código es de un administrador de
-- restaurante (usuario_id) o de un administrador de la consola de YUZU (administrador_id), nunca de los dos (se revisa
-- en el código: MySQL no deja usar un CHECK sobre columnas con ON DELETE CASCADE).
--
-- Además, desde la consola de YUZU se le puede quitar el 2FA a un administrador de restaurante que perdió su celular:
-- queda anotado cuándo y quién lo hizo, para que el administrador lo vea en su pantalla de Seguridad.

CREATE TABLE codigos_respaldo_2fa (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    usuario_id BIGINT NULL,
    administrador_id BIGINT NULL,
    codigo_hash CHAR(64) NOT NULL,
    usado_en DATETIME(6) NULL,
    creado_en DATETIME(6) NOT NULL,
    KEY idx_codigos_respaldo_usuario (usuario_id),
    KEY idx_codigos_respaldo_administrador (administrador_id),
    CONSTRAINT fk_codigos_respaldo_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id) ON DELETE CASCADE,
    CONSTRAINT fk_codigos_respaldo_administrador FOREIGN KEY (administrador_id)
        REFERENCES administradores_plataforma (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE usuarios
    ADD COLUMN dos_factores_quitado_en DATETIME(6) NULL,
    ADD COLUMN dos_factores_quitado_por VARCHAR(60) NULL;
