-- Precuenta, comandas impresas, áreas de preparación y formatos de impresión.

-- Áreas de preparación además de la "Cocina" de siempre (que es "sin área", NULL). Por ejemplo "Bar".
CREATE TABLE areas_preparacion (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    nombre VARCHAR(30) NOT NULL,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en DATETIME(6) NOT NULL,
    UNIQUE KEY uk_areas_nombre (restaurante_id, nombre),
    CONSTRAINT fk_areas_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE categorias
    ADD COLUMN area_id BIGINT NULL,
    ADD CONSTRAINT fk_categorias_area FOREIGN KEY (area_id) REFERENCES areas_preparacion (id);

-- El área con la que se mandó cada plato (se copia al enviar la comanda).
ALTER TABLE pedido_items
    ADD COLUMN area_id BIGINT NULL;

-- Precuenta entregada: la mesa se ve "Por cobrar". Se borra si la cuenta cambia.
ALTER TABLE pedidos
    ADD COLUMN precuenta_en DATETIME(6) NULL,
    ADD COLUMN precuenta_por VARCHAR(150) NULL,
    ADD COLUMN precuenta_veces INT NOT NULL DEFAULT 0;

-- Todo lo que se manda a imprimir (comandas, anulaciones y precuentas). El contenido queda como estaba al crearlo,
-- así una reimpresión sale igual. "tomada_en" marca que un equipo con impresora ya la sacó.
CREATE TABLE impresiones (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    pedido_id BIGINT NOT NULL,
    tipo VARCHAR(10) NOT NULL,
    area_id BIGINT NULL,
    numero INT NULL,
    copia BOOLEAN NOT NULL DEFAULT FALSE,
    enviado_en DATETIME(6) NULL,
    contenido MEDIUMTEXT NOT NULL,
    creado_por VARCHAR(150) NOT NULL,
    creado_en DATETIME(6) NOT NULL,
    tomada_en DATETIME(6) NULL,
    KEY ix_impresiones_pendientes (restaurante_id, tomada_en, creado_en),
    KEY ix_impresiones_pedido (restaurante_id, pedido_id),
    CONSTRAINT fk_impresiones_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id),
    CONSTRAINT fk_impresiones_pedido FOREIGN KEY (pedido_id) REFERENCES pedidos (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- El número de comanda del día (vuelve a 1 cada día, hora de Lima).
CREATE TABLE contador_comandas (
    restaurante_id BIGINT NOT NULL,
    fecha DATE NOT NULL,
    ultimo INT NOT NULL,
    PRIMARY KEY (restaurante_id, fecha),
    CONSTRAINT fk_contador_comandas_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Cómo sale cada documento. El ancho y el mensaje del ticket siguen en datos_negocio.
CREATE TABLE formatos_impresion (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    restaurante_id BIGINT NOT NULL,
    documento VARCHAR(10) NOT NULL,
    ancho_mm INT NOT NULL,
    letra VARCHAR(10) NOT NULL,
    copias INT NOT NULL,
    titulo VARCHAR(40) NULL,
    mensaje VARCHAR(120) NULL,
    ocultos VARCHAR(200) NOT NULL,
    UNIQUE KEY uk_formatos (restaurante_id, documento),
    CONSTRAINT fk_formatos_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE logos_negocio (
    restaurante_id BIGINT PRIMARY KEY,
    datos MEDIUMBLOB NOT NULL,
    actualizado_en DATETIME(6) NOT NULL,
    CONSTRAINT fk_logos_restaurante FOREIGN KEY (restaurante_id) REFERENCES restaurantes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
