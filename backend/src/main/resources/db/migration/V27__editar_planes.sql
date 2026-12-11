-- Editar planes desde la consola de YUZU (Mejora 10).
--
-- Los planes ahora se crean y se cambian desde la consola (nombre, precio y límites): queda anotado el último cambio.
--
-- Cobro automático (Culqi): cada suscripción queda atada al monto con que se activó. Ahora se guarda ese monto, para
-- (1) anotar en cada cobro lo que Culqi de verdad cobró y (2) saber qué cobros quedaron con un precio que ya no es el
-- del plan. Cuando cambia el precio de un plan (o el restaurante pasa a otro plan), su cobro automático se cancela en
-- Culqi y se anota el motivo, para pedirle en "Mi plan" que lo active de nuevo con el precio nuevo.

ALTER TABLE planes
    ADD COLUMN actualizado_en DATETIME(6) NULL,
    ADD COLUMN actualizado_por VARCHAR(60) NULL;

ALTER TABLE culqi_suscripciones
    ADD COLUMN monto DECIMAL(10,2) NULL,
    -- CAMBIO_PRECIO, CAMBIO_PLAN, RESTAURANTE (lo canceló él mismo) o CULQI (lo canceló Culqi).
    ADD COLUMN cancelada_motivo VARCHAR(20) NULL,
    ADD COLUMN cancelada_en DATETIME(6) NULL;

-- Hasta hoy el precio de un plan nunca había cambiado: el monto de cada suscripción es el precio del plan de Culqi
-- con que se creó.
UPDATE culqi_suscripciones s
    JOIN planes p ON p.culqi_plan_id = s.culqi_plan_id
SET s.monto = p.precio_mensual;
