-- Compras: descuento del comprobante, cómo se trató el IGV y si sus precios sirven de referencia; y el rubro del
-- proveedor. Las compras de antes quedan sin descuento, sin dato de IGV y actualizando precios.
ALTER TABLE compras
    ADD COLUMN descuento DECIMAL(12,2) NOT NULL DEFAULT 0,
    -- INCLUIDO (los precios ya lo traen), SUMADO (se agregó 18 %) o EXONERADO.
    ADD COLUMN igv_modo VARCHAR(10) NULL,
    ADD COLUMN actualiza_precio BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE proveedores
    ADD COLUMN rubro VARCHAR(80) NULL;
