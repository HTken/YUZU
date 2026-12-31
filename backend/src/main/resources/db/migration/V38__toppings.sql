-- Toppings y opciones de los platos: grupos ("Extras", "Tamaño", "Término") con opciones gratis o con precio, que se
-- asignan a los platos. Lo elegido en un pedido se copia en la línea y su precio ya va sumado en precio_unitario.
CREATE TABLE grupos_opciones (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    nombre VARCHAR(40) NOT NULL,
    -- Cuántas hay que elegir como mínimo (0 = opcional) y como máximo.
    minimo INT NOT NULL DEFAULT 0,
    maximo INT NOT NULL DEFAULT 1,
    creado_en DATETIME(6) NOT NULL,
    CONSTRAINT uk_grupos_opciones_nombre UNIQUE (restaurante_id, nombre),
    CONSTRAINT fk_grupos_opciones_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE opciones (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    grupo_id BIGINT NOT NULL,
    nombre VARCHAR(60) NOT NULL,
    precio DECIMAL(10,2) NOT NULL DEFAULT 0,
    orden INT NOT NULL DEFAULT 0,
    -- false = agotada: no se ofrece hasta volver a marcarla.
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    KEY ix_opciones_grupo (restaurante_id, grupo_id),
    CONSTRAINT fk_opciones_grupo FOREIGN KEY (grupo_id) REFERENCES grupos_opciones (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE producto_grupos (
    producto_id BIGINT NOT NULL,
    grupo_id BIGINT NOT NULL,
    restaurante_id BIGINT NOT NULL,
    PRIMARY KEY (producto_id, grupo_id),
    KEY ix_producto_grupos_restaurante (restaurante_id),
    CONSTRAINT fk_producto_grupos_producto FOREIGN KEY (producto_id) REFERENCES productos (id),
    CONSTRAINT fk_producto_grupos_grupo FOREIGN KEY (grupo_id) REFERENCES grupos_opciones (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Lo que se eligió en cada plato pedido, como JSON: [{"id":3,"grupo":"Tamaño","nombre":"Fuente","precio":18.00}].
ALTER TABLE pedido_items
    ADD COLUMN opciones TEXT NULL;

-- En la comanda, el precio de los toppings no se imprime si no se pide (como el resto de precios).
UPDATE formatos_impresion SET ocultos = CONCAT_WS(',', NULLIF(ocultos, ''), 'PRECIO_OPCIONES')
    WHERE documento = 'COMANDA';
