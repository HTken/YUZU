#!/usr/bin/env bash
# SOLO PARA UNA EMERGENCIA: reemplaza la base de producción por un respaldo. Todo lo que pasó después de ese respaldo
# (ventas, pedidos, restaurantes nuevos…) se pierde. Para comprobar un respaldo sin tocar nada, usa
# scripts/probar-restauracion.sh.
#
#   1. Comprueba que el respaldo se abre con la frase del .env y está completo (antes de tocar nada).
#   2. Pide escribir RESTAURAR.
#   3. Guarda una copia de cómo está la base ahora (respaldos/antes-de-restaurar-….sql.gz.gpg), por si acaso.
#   4. Para el backend, reemplaza la base y lo vuelve a arrancar.
#
# Uso: scripts/restaurar-produccion.sh yuzu-2027-01-15_0300.sql.gz.gpg     (lo baja de Spaces)
#      scripts/restaurar-produccion.sh respaldos/yuzu-2027-01-15_0300.sql.gz.gpg   (uno que ya está en el servidor)

# shellcheck source-path=SCRIPTDIR source=respaldo-comun.sh
. "$(dirname "${BASH_SOURCE[0]}")/respaldo-comun.sh"

[[ $# -eq 1 ]] || fallar "Dime qué respaldo restaurar, por ejemplo: scripts/restaurar-produccion.sh yuzu-2027-01-15_0300.sql.gz.gpg"

cargar_env
revisar_herramientas
revisar_frase
mkdir -p "$CARPETA_RESPALDOS"
chmod 700 "$CARPETA_RESPALDOS"
umask 077

ARCHIVO="$(basename "$1")"
BAJADO=""
trap '[[ -z "$BAJADO" ]] || rm -f "$CARPETA_RESPALDOS/$BAJADO"' EXIT

if [[ -f "$CARPETA_RESPALDOS/$ARCHIVO" ]]; then
    ORIGEN="$CARPETA_RESPALDOS/$ARCHIVO"
    decir "Uso el respaldo que ya está en este servidor: respaldos/$ARCHIVO"
else
    configurar_spaces
    BAJADO="restaurar-$ARCHIVO"
    rclone_spaces copyto "$REMOTO/$ARCHIVO" "/datos/$BAJADO" \
        || fallar "No encuentro $ARCHIVO ni en respaldos/ ni en Spaces."
    ORIGEN="$CARPETA_RESPALDOS/$BAJADO"
    decir "Bajado de Spaces: $ARCHIVO"
fi

# 1. Antes de tocar nada: que se abra y esté completo.
ultima_linea="$(descifrar "$ORIGEN" | gunzip | tail -n 1)" \
    || fallar "No se pudo abrir el respaldo (¿la frase del .env es la misma con la que se hizo?). No se tocó nada."
[[ "$ultima_linea" == "-- Dump completed"* ]] || fallar "Ese respaldo está incompleto. No se tocó nada."

# 2. Confirmar.
echo
echo "  Vas a REEMPLAZAR la base de producción por el respaldo $ARCHIVO."
echo "  Todo lo que se registró después de ese respaldo se va a perder."
echo "  El sistema va a estar parado uno o dos minutos."
echo
read -r -p "  Para seguir escribe RESTAURAR (en mayúsculas): " respuesta
[[ "$respuesta" == "RESTAURAR" ]] || fallar "No escribiste RESTAURAR. No se tocó nada."

# 3. Copia de cómo está ahora (solo en este servidor; no se sube ni se borra sola).
COPIA="$CARPETA_RESPALDOS/antes-de-restaurar-$(TZ=America/Lima date '+%Y-%m-%d_%H%M').sql.gz.gpg"
volcar_base | gzip -6 | cifrar -o "$COPIA"
decir "Copia de cómo estaba la base: respaldos/$(basename "$COPIA")"

# 4. Reemplazar, con el backend parado para que nadie escriba a la mitad.
docker compose stop backend
decir "Backend parado. Reemplazando la base…"
if ! { echo "DROP DATABASE IF EXISTS $BASE_DE_DATOS;"; descifrar "$ORIGEN" | gunzip; } \
    | docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot'; then
    fallar "Falló la carga. El backend quedó parado. Para volver a como estaba: scripts/restaurar-produccion.sh $(basename "$COPIA")"
fi
decir "Base reemplazada. Arrancando el backend…"
desde="$(date -u '+%Y-%m-%dT%H:%M:%SZ')"
docker compose start backend
for _ in $(seq 1 60); do
    if docker compose logs --since "$desde" backend 2>&1 | grep -q 'Started YuzuBackendApplication'; then
        version="$(docker compose logs --since "$desde" backend 2>&1 | grep -o 'now at version v[0-9]*' | tail -n 1 | grep -o '[0-9]*$' || true)"
        if [[ -n "$version" ]]; then
            decir "✓ Listo: el backend arrancó con la base del respaldo $ARCHIVO y le aplicó las migraciones hasta V$version."
        else
            decir "✓ Listo: el backend arrancó con la base del respaldo $ARCHIVO (sus migraciones ya estaban al día)."
        fi
        exit 0
    fi
    sleep 3
done
fallar "La base se reemplazó, pero el backend no terminó de arrancar en 3 minutos. Mira: docker compose logs backend --tail=80"
