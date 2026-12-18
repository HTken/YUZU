-- Cambiar la contraseña del SUPERADMIN desde la consola (Mi cuenta).
-- clave_version sube en 1 cada vez que cambia la contraseña. El token de la consola lleva la versión con que se
-- emitió ("cv"); si ya no coincide, esa sesión deja de servir (así se cierran las otras sesiones abiertas).
-- clave_cambiada_en es solo para mostrar la fecha en Mi cuenta (NULL = nunca la cambió desde la consola).

ALTER TABLE administradores_plataforma
    ADD COLUMN clave_version INT NOT NULL DEFAULT 0,
    ADD COLUMN clave_cambiada_en DATETIME NULL;
