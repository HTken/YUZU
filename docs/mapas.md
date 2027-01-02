# Mapas del delivery

En **Nuevo delivery** hay dos cosas distintas:

| Qué | Necesita clave | Notas |
|---|---|---|
| Botones "Abrir en Google Maps", "Apple Maps", "Copiar enlace" y "Enviar por WhatsApp" | No | Son enlaces oficiales: funcionan siempre. |
| Ver el mapa dentro de la ventana | Recomendada | Sin clave se intenta la vista antigua de Google, que Google no documenta y puede no mostrarse. |

El mapa de Apple no se puede mostrar dentro de YUZU sin una cuenta de desarrollador de Apple (de pago): solo se abre.

## Poner la clave de Google (opcional)

La vista de mapa usa **Maps Embed API**, que Google no cobra, pero pide crear una clave en Google Cloud (al crearla
puede pedir una tarjeta).

1. Entra a <https://console.cloud.google.com>, crea un proyecto (por ejemplo, "YUZU").
2. En **APIs y servicios > Biblioteca**, busca **Maps Embed API** y actívala.
3. En **APIs y servicios > Credenciales**, **Crear credenciales > Clave de API**.
4. **Limita la clave** (es una clave que ve el navegador):
   - Restricciones de aplicación: **Sitios web**, con `http://*.localhost:4200/*` (tu PC) y `https://*.yuzusato.com/*`.
   - Restricciones de API: solo **Maps Embed API**.
5. En tu PC, agrega en `backend/src/main/resources/application-local.properties` (ese archivo no se sube nunca):

   ```properties
   yuzu.mapas.google-key=AQUI_TU_CLAVE
   ```

   En el servidor va en el `.env`, en `YUZU_MAPAS_GOOGLE_KEY`.
6. Reinicia el backend.

La **distancia y el tiempo** los muestra el propio mapa de Google cuando se ve la ruta. YUZU no calcula el costo de
envío a partir de la distancia: eso pediría otra API de Google, de pago.

## De dónde sale cada punto

- **Origen:** la dirección del local en Configuración > Datos del negocio. Sin ella solo se marca el destino.
- **Destino:** las coordenadas de la ubicación que mandó el cliente, si el enlace las trae; si no, la dirección escrita.
  Los enlaces cortos (`maps.app.goo.gl`) no traen coordenadas: "Abrir en Google Maps" abre el enlace tal cual.
- Solo se guardan enlaces `https` de Google Maps o Apple Maps, o coordenadas (`ReglasEntrega.ubicacion`).
