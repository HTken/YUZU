-- Si la comanda se imprime sola al enviar a cocina (Configuración > Comandas, precuenta y ticket > Comanda). Apagada,
-- el pedido solo aparece en la pantalla de Cocina; se puede imprimir a mano. Solo se usa en el formato COMANDA.
ALTER TABLE formatos_impresion
    ADD COLUMN automatica BOOLEAN NOT NULL DEFAULT TRUE;
