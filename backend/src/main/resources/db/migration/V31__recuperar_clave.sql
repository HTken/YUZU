-- Recuperar la contraseña por correo y confirmar el correo de cada cuenta (con un código de 6 números).
--
-- usuarios.email_confirmado_en: cuándo la persona confirmó que el correo es suyo (con el código que le llegó). Solo
--   con un correo confirmado se puede recuperar la contraseña. Los correos que ya estaban guardados quedan sin
--   confirmar (NULL): cada administrador lo confirma una vez en Configuración > Seguridad.
-- usuarios.clave_version: sube en 1 cada vez que cambia la contraseña. El token lleva la versión con que se emitió
--   ("cv"); si ya no coincide, esa sesión deja de servir (así se cierran las sesiones abiertas en otros equipos).
-- usuarios.clave_cambiada_en: solo para mostrar cuándo cambió por última vez.

ALTER TABLE usuarios
    ADD COLUMN email_confirmado_en DATETIME NULL,
    ADD COLUMN clave_version INT NOT NULL DEFAULT 0,
    ADD COLUMN clave_cambiada_en DATETIME NULL;

-- Los códigos que se mandan por correo. Nunca se guarda el código: solo su huella (HMAC-SHA256 con el secreto del
-- servidor). Un código sirve una sola vez, vence a los 15 minutos y aguanta 5 intentos.
CREATE TABLE codigos_correo (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    proposito VARCHAR(20) NOT NULL,
    correo VARCHAR(150) NOT NULL,
    huella CHAR(64) NOT NULL,
    creado_en DATETIME(6) NOT NULL,
    vence_en DATETIME(6) NOT NULL,
    intentos INT NOT NULL DEFAULT 0,
    usado_en DATETIME(6) NULL,
    KEY ix_codigos_correo_usuario (usuario_id, proposito, creado_en),
    CONSTRAINT fk_codigos_correo_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
