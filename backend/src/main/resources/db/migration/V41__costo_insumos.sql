-- Cuánto cuesta cada insumo, escrito en su ficha: "jaba de 10 unidades a S/ 160", la merma y el proveedor habitual.
-- Manda lo más nuevo: esto o la última compra o entrada con precio (costo_en dice cuándo se escribió).
ALTER TABLE insumos
    ADD COLUMN presentacion VARCHAR(40) NULL,
    ADD COLUMN presentacion_cantidad DECIMAL(12,3) NULL,
    ADD COLUMN presentacion_costo DECIMAL(10,2) NULL,
    ADD COLUMN costo_en DATETIME(6) NULL,
    ADD COLUMN merma_pct DECIMAL(5,2) NOT NULL DEFAULT 0,
    ADD COLUMN proveedor_id BIGINT NULL,
    ADD CONSTRAINT fk_insumos_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedores (id);
