-- Mejora 5 (pantallas en tiempo real): quién abrió la cuenta, por su id de usuario, para avisarle solo a él
-- cuando cocina tenga listos sus platos. Hasta ahora solo se guardaba el nombre (columna mozo), que puede
-- repetirse entre dos personas o cambiar. Las cuentas de antes quedan sin él (vacío): no reciben ese aviso.
ALTER TABLE pedidos
    ADD COLUMN mozo_id BIGINT NULL AFTER mozo;
