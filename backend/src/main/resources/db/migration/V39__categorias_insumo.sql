-- Categorías de insumos (Verduras, Carnes, Abarrotes…), para ordenar el inventario. Un insumo puede no tener
-- categoría. Los toppings ya se ordenan por sus grupos y las recetas por las categorías de la carta.
CREATE TABLE categorias_insumo (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    nombre VARCHAR(40) NOT NULL,
    creado_en DATETIME(6) NOT NULL,
    CONSTRAINT uk_categorias_insumo_nombre UNIQUE (restaurante_id, nombre),
    CONSTRAINT fk_categorias_insumo_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE insumos
    ADD COLUMN categoria_id BIGINT NULL,
    ADD CONSTRAINT fk_insumos_categoria FOREIGN KEY (categoria_id) REFERENCES categorias_insumo (id);
