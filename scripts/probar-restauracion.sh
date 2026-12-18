#!/usr/bin/env bash
# Comprueba que un respaldo de verdad se puede restaurar, SIN tocar la base de producción:
#
#   1. Baja de Spaces el respaldo más reciente (o el que le digas).
#   2. Lo abre con la frase del .env y lo carga en un MySQL temporal, aparte (no se conecta a nada más).
#   3. Compara lo que trae con la base de producción: versión de las migraciones, tablas y cuántos restaurantes,
#      usuarios, ventas y fotos hay.
#   4. Borra el MySQL temporal y el archivo bajado.
#
# Uso: scripts/probar-restauracion.sh --lista                 (solo muestra los respaldos que hay en Spaces)
#      scripts/probar-restauracion.sh                         (el más reciente de Spaces)
#      scripts/probar-restauracion.sh yuzu-2027-01-15_0300.sql.gz.gpg   (uno en particular)
# Lo programa scripts/programar-respaldos.sh una vez al mes; si falla, avisa a Healthchecks.io.

# shellcheck source-path=SCRIPTDIR source=respaldo-comun.sh
. "$(dirname "${BASH_SOURCE[0]}")/respaldo-comun.sh"

cargar_env
revisar_herramientas
revisar_frase
configurar_spaces

if [[ "${1:-}" == "--lista" ]]; then
    decir "Respaldos en Spaces ($YUZU_SPACES_BUCKET/$PREFIJO_REMOTO), del más viejo al más nuevo:"
    rclone_spaces lsf "$REMOTO" --include 'yuzu-*.sql.gz.gpg' --format "ps" --separator "  " | sort \
        | awk '{ printf "  %s  (%.0f KB)\n", $1, $2 / 1024 }'
    exit 0
fi

CONTENEDOR="yuzu-prueba-restauracion"
CLAVE_TEMPORAL="$(head -c 18 /dev/urandom | base64 | tr -dc 'A-Za-z0-9')"
BAJADO=""

terminar() {
    local estado=$?
    [[ -n "$ULTIMO_ERROR" ]] || ULTIMO_ERROR="un comando terminó con error $estado"
    docker rm -f "$CONTENEDOR" >/dev/null 2>&1 || true
    [[ -z "$BAJADO" ]] || rm -f "$CARPETA_RESPALDOS/$BAJADO"
    if ((estado != 0)); then
        avisar_healthchecks falla "Falló la prueba de restauración: ${ULTIMO_ERROR%.}. Revisa el log en el servidor."
    fi
}
trap terminar EXIT

# 1. Cuál respaldo.
if [[ $# -ge 1 ]]; then
    ARCHIVO="$(basename "$1")"
else
    ARCHIVO="$(rclone_spaces lsf "$REMOTO" --include 'yuzu-*.sql.gz.gpg' | sort | tail -n 1)"
    [[ -n "$ARCHIVO" ]] || fallar "No hay ningún respaldo en Spaces ($YUZU_SPACES_BUCKET/$PREFIJO_REMOTO)."
fi
[[ "$ARCHIVO" == yuzu-*.sql.gz.gpg ]] || fallar "Ese no parece un respaldo de YUZU: $ARCHIVO"
decir "Pruebo el respaldo $ARCHIVO."

BAJADO="prueba-$ARCHIVO"
rclone_spaces copyto "$REMOTO/$ARCHIVO" "/datos/$BAJADO" \
    || fallar "No se pudo bajar $ARCHIVO de Spaces (¿existe? mira la lista con: scripts/probar-restauracion.sh --lista)."
decir "Bajado de Spaces ($(du -h "$CARPETA_RESPALDOS/$BAJADO" | cut -f1))."

# 2. Un MySQL temporal, sin puertos abiertos.
docker rm -f "$CONTENEDOR" >/dev/null 2>&1 || true
docker run -d --name "$CONTENEDOR" -e MYSQL_ROOT_PASSWORD="$CLAVE_TEMPORAL" "$IMAGEN_MYSQL" >/dev/null
decir "Arrancando un MySQL temporal para la prueba…"
for _ in $(seq 1 90); do
    if docker exec -e MYSQL_PWD="$CLAVE_TEMPORAL" "$CONTENEDOR" mysqladmin ping -h 127.0.0.1 -uroot --silent >/dev/null 2>&1; then
        listo=1
        break
    fi
    sleep 2
done
[[ "${listo:-}" == 1 ]] || fallar "El MySQL temporal no arrancó en 3 minutos."

descifrar "$CARPETA_RESPALDOS/$BAJADO" | gunzip \
    | docker exec -i -e MYSQL_PWD="$CLAVE_TEMPORAL" "$CONTENEDOR" mysql -uroot \
    || fallar "No se pudo cargar el respaldo (¿la frase del .env es la misma con la que se hizo?)."
decir "Cargado en el MySQL temporal."

# 3. Qué trae, comparado con producción.
consultar_prueba() {
    docker exec -i -e MYSQL_PWD="$CLAVE_TEMPORAL" "$CONTENEDOR" mysql -uroot -N -B "$BASE_DE_DATOS" <<<"$1"
}
CUENTAS="SELECT
  (SELECT MAX(CAST(version AS UNSIGNED)) FROM flyway_schema_history WHERE success = 1 AND version IS NOT NULL),
  (SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0),
  (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()),
  (SELECT COUNT(*) FROM restaurantes),
  (SELECT COUNT(*) FROM usuarios),
  (SELECT COUNT(*) FROM pedidos WHERE estado = 'PAGADO'),
  (SELECT COUNT(*) FROM producto_fotos),
  (SELECT COUNT(*) FROM administradores_plataforma);"

read -r v_prueba fallidas_prueba tablas_prueba rest_prueba usu_prueba ventas_prueba fotos_prueba adm_prueba \
    <<<"$(consultar_prueba "$CUENTAS")" || fallar "El respaldo cargó, pero no se pudo leer (¿le faltan tablas?)."

if produccion="$(consultar_produccion "$CUENTAS" 2>/dev/null)"; then
    read -r v_prod _ tablas_prod rest_prod usu_prod ventas_prod fotos_prod adm_prod <<<"$produccion"
else
    v_prod="?"; tablas_prod="?"; rest_prod="?"; usu_prod="?"; ventas_prod="?"; fotos_prod="?"; adm_prod="?"
fi

printf '\n  %-34s %12s %12s\n' "" "Respaldo" "Producción"
printf '  %-34s %12s %12s\n' "Versión de las migraciones" "V$v_prueba" "V$v_prod"
printf '  %-34s %12s %12s\n' "Tablas" "$tablas_prueba" "$tablas_prod"
printf '  %-34s %12s %12s\n' "Restaurantes" "$rest_prueba" "$rest_prod"
printf '  %-34s %12s %12s\n' "Usuarios" "$usu_prueba" "$usu_prod"
printf '  %-34s %12s %12s\n' "Ventas cobradas" "$ventas_prueba" "$ventas_prod"
printf '  %-34s %12s %12s\n' "Fotos de platos" "$fotos_prueba" "$fotos_prod"
printf '  %-34s %12s %12s\n\n' "Administradores de la consola" "$adm_prueba" "$adm_prod"

((fallidas_prueba == 0)) || fallar "El respaldo trae una migración que había fallado."
((adm_prueba > 0)) || fallar "El respaldo no trae ningún administrador de la consola: no serviría para entrar."
if [[ "$v_prod" != "?" && "$v_prueba" != "$v_prod" ]]; then
    decir "Ojo: el respaldo es de antes de la última actualización (V$v_prueba; producción está en V$v_prod)."
    decir "Si lo restauras, el backend aplicará las migraciones que falten al arrancar."
fi
decir "✓ El respaldo $ARCHIVO se puede restaurar. (Que producción tenga más ventas es normal: siguió vendiendo.)"
