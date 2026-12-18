# Respaldos de la base de YUZU

Guía para el servidor (DigitalOcean). Los pasos de "Dejarlo andando" se hacen **una sola vez**, el día del
despliegue, después de que YUZU ya esté corriendo con `docker compose up -d --build`.

## Qué hace, en corto

- **Todos los días a las 3:00 a. m. de Lima** el servidor saca una copia completa de la base (`scripts/respaldo.sh`):
  - la comprime y la **cifra** (la guarda con candado) con tu frase secreta;
  - comprueba que se abre y que la copia llegó completa;
  - guarda los **últimos 7 días** en el propio servidor (carpeta `respaldos/`);
  - sube la copia a **DigitalOcean Spaces**, un "disco" aparte del servidor, donde se guardan los **últimos 30 días**;
  - le avisa a **Healthchecks.io**. Si un día ese aviso no llega (falló, o el servidor estaba apagado), Healthchecks.io
    te manda un correo.
- **El día 1 de cada mes a las 4:00 a. m.** prueba sola que el respaldo más reciente se puede restaurar
  (`scripts/probar-restauracion.sh`). Lo carga en un MySQL temporal, aparte de la base real, y lo compara con
  producción. Si falla, también te llega el correo de Healthchecks.io.
- La base guarda también las fotos de los platos, así que el respaldo las trae.
- Mientras se saca la copia, YUZU sigue funcionando normal: nadie tiene que salir del sistema.

**Lo más importante:** la frase secreta (`YUZU_RESPALDO_FRASE`) tiene que estar guardada **también fuera del
servidor**, en papel o en un gestor de contraseñas. Si un día pierdes el servidor, es lo único que te permite abrir
los respaldos de Spaces. **Sin la frase, nadie puede abrirlos: ni tú, ni DigitalOcean, ni yo.**

## Dejarlo andando (una sola vez)

1. **Crear el Space** (en el panel de DigitalOcean: Spaces Object Storage → Create):
   - en la misma región que el Droplet (por ejemplo, NYC3);
   - con un nombre único, por ejemplo `yuzu-respaldos-` seguido de algo tuyo;
   - con la lista de archivos **restringida** (no pública).

   Cuesta unos US$ 5 al mes (incluye 250 GB; los respaldos de YUZU ocupan muy poco).
2. **Crear una llave solo para ese Space** (Spaces Object Storage → Access Keys): con acceso **limitado** a ese
   Space y permiso de leer, escribir y borrar. Te muestra dos valores: la llave ("Access Key") y el secreto
   ("Secret Key"). **El secreto se ve una sola vez:** cópialo directo al `.env` del paso 4, no al chat.
3. **Healthchecks.io** (gratis):
   - Crea una cuenta y un chequeo llamado "YUZU respaldos".
   - En "Schedule", elige Cron, escribe `0 8 * * *`, zona horaria `UTC` y un margen ("Grace Time") de 2 horas.
   - Copia la dirección de "ping": empieza con `https://hc-ping.com/`.
4. **Escribir en el `.env` del servidor** (`nano .env`, siempre entre comillas simples):
   - `YUZU_RESPALDO_FRASE`: una frase larga, de al menos 20 caracteres. Anótala también en papel.
   - `YUZU_SPACES_BUCKET`: el nombre del Space.
   - `YUZU_SPACES_REGION`: la región (por ejemplo `nyc3`).
   - `YUZU_SPACES_KEY` y `YUZU_SPACES_SECRET`: los dos valores de la llave del paso 2.
   - `YUZU_HEALTHCHECKS_URL`: la dirección de ping del paso 3.
5. **Probarlo a mano, en este orden:**
   ```bash
   scripts/respaldo.sh
   ```
   Debe terminar en "Listo." y en Healthchecks.io el chequeo debe ponerse en verde.
   ```bash
   scripts/probar-restauracion.sh
   ```
   Debe terminar en "✓ El respaldo … se puede restaurar.".
6. **Programarlo:**
   ```bash
   scripts/programar-respaldos.sh
   ```
   Se puede correr varias veces sin que se duplique nada.

## Revisar que todo anda

- En Healthchecks.io el chequeo está en verde.
- En el servidor, lo que pasó cada noche queda anotado:
  ```bash
  tail -n 20 respaldos/respaldo.log
  ```

## Si un día hay que volver a un respaldo (emergencia)

Primero, sin tocar nada, mira cuáles hay:
```bash
scripts/probar-restauracion.sh --lista
```
Y prueba el que quieres:
```bash
scripts/probar-restauracion.sh yuzu-2027-01-15_0300.sql.gz.gpg
```
Si estás seguro, este **reemplaza la base de producción**. Se pierde todo lo que se registró después de ese respaldo.
```bash
scripts/restaurar-produccion.sh yuzu-2027-01-15_0300.sql.gz.gpg
```
Antes de tocar nada, el script hace esto:
- comprueba que el respaldo se abre y está completo;
- te pide escribir `RESTAURAR`;
- guarda una copia de cómo estaba la base (`respaldos/antes-de-restaurar-….sql.gz.gpg`), por si quieres volver
  atrás.

Después para el backend uno o dos minutos y lo vuelve a arrancar.

## Si cambias la frase secreta

Los respaldos que ya existen se siguen abriendo **solo con la frase anterior**. Anota las dos (y desde qué fecha vale
la nueva) hasta que pasen 30 días y los respaldos viejos se borren solos.
