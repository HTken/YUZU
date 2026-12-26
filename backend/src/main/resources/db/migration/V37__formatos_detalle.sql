-- Configuración de comanda, precuenta y ticket con más detalle: qué datos salen (la lista de ocultos crece), tamaño
-- y negrita por sección, y el desglose de IGV (opcional).
ALTER TABLE formatos_impresion
    MODIFY COLUMN ocultos VARCHAR(600) NOT NULL,
    -- "CABECERA_GRANDE,CABECERA_NEGRITA,..."; NULL = los de fábrica.
    ADD COLUMN estilos VARCHAR(300) NULL,
    -- Porcentaje de IGV a desglosar en la precuenta y el ticket; NULL = no se muestra.
    ADD COLUMN igv DECIMAL(4,1) NULL;

-- Los formatos ya guardados siguen saliendo como antes: lo nuevo que de fábrica no se imprime se agrega como oculto.
UPDATE formatos_impresion SET ocultos = CONCAT_WS(',', NULLIF(ocultos, ''), 'PRECIO_UNITARIO', 'TOTAL')
    WHERE documento = 'COMANDA';
UPDATE formatos_impresion SET ocultos = CONCAT_WS(',', NULLIF(ocultos, ''), 'EN_LETRAS')
    WHERE documento = 'PRECUENTA';
-- Antes "RUC" ocultaba también la razón social; ahora son dos casillas.
UPDATE formatos_impresion SET ocultos = CONCAT_WS(',', ocultos, 'RAZON_SOCIAL')
    WHERE documento <> 'COMANDA' AND FIND_IN_SET('RUC', ocultos);
