-- La ubicación que manda el cliente de un delivery: un enlace de Google Maps o Apple Maps, o sus coordenadas.
ALTER TABLE pedidos ADD COLUMN ubicacion VARCHAR(1000) NULL;
