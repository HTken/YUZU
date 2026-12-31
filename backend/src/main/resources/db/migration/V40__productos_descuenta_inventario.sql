-- "Descontar inventario al vender": apagado, la receta del producto solo sirve para ver su costo y su margen.
ALTER TABLE productos
    ADD COLUMN descuenta_inventario BOOLEAN NOT NULL DEFAULT TRUE;
