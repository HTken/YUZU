-- Quién anuló una cuenta que no se llegó a cobrar (para el informe de cuentas anuladas). Las ventas ya cobradas que
-- se anulan lo guardan en anulado_cobro_por desde antes. Las anuladas antes de esta versión quedan sin dato.
ALTER TABLE pedidos
    ADD COLUMN anulado_por VARCHAR(150) NULL;
