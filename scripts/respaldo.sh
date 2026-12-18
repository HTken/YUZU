#!/usr/bin/env bash
# Respaldo diario de la base de YUZU (lo corre el servidor solo, cada madrugada: ver scripts/programar-respaldos.sh).
#
#   1. Saca una copia completa de la base (mysqldump) sin parar el sistema.
#   2. La comprime y la cifra con la frase de YUZU_RESPALDO_FRASE (sin esa frase nadie puede leerla, tampoco tú).
#   3. Comprueba que el archivo se puede abrir y que la copia llegó completa.
#   4. La guarda en respaldos/ (los últimos 7 días) y la sube a DigitalOcean Spaces (los últimos 30 días).
#   5. Le avisa a Healthchecks.io si salió bien o mal.
#
# Uso: scripts/respaldo.sh        (desde cualquier carpeta)

# shellcheck source-path=SCRIPTDIR source=respaldo-comun.sh
. "$(dirname "${BASH_SOURCE[0]}")/respaldo-comun.sh"

DIAS_LOCALES=7
DIAS_EN_SPACES=30

cargar_env
revisar_herramientas
revisar_frase
configurar_spaces
mkdir -p "$CARPETA_RESPALDOS"
chmod 700 "$CARPETA_RESPALDOS"

# Uno a la vez: si el de ayer sigue corriendo (algo raro pasó), este no se mete.
exec 9>"$CARPETA_RESPALDOS/.respaldo.lock"
flock -n 9 || fallar "Ya hay otro respaldo corriendo. Espera a que termine."

ARCHIVO="yuzu-$(TZ=America/Lima date '+%Y-%m-%d_%H%M').sql.gz.gpg"
DESTINO="$CARPETA_RESPALDOS/$ARCHIVO"
TEMPORAL="$DESTINO.incompleto"
umask 077

# Pase lo que pase: no deja archivos a medias y, si algo falló, le avisa a Healthchecks.io con el motivo.
terminar() {
    local estado=$?
    [[ -n "$ULTIMO_ERROR" ]] || ULTIMO_ERROR="un comando terminó con error $estado"
    rm -f "$TEMPORAL"
    if ((estado != 0)); then
        avisar_healthchecks falla "Falló el respaldo: ${ULTIMO_ERROR%.}. Revisa respaldos/respaldo.log en el servidor."
    fi
}
trap terminar EXIT

avisar_healthchecks inicio
decir "Empieza el respaldo de la base $BASE_DE_DATOS."

# 1 y 2: copia, comprime y cifra sin dejar nunca la copia sin cifrar en el disco.
if ! volcar_base | gzip -6 | cifrar -o "$TEMPORAL"; then
    fallar "No se pudo sacar la copia de la base. ¿Está corriendo MySQL? Míralo con: docker compose ps"
fi

# 3: se puede abrir con la frase y la copia está completa (mysqldump escribe esto en la última línea).
ultima_linea="$(descifrar "$TEMPORAL" | gunzip | tail -n 1)"
[[ "$ultima_linea" == "-- Dump completed"* ]] \
    || fallar "El respaldo quedó incompleto (no termina como debe). No se subió nada."
mv "$TEMPORAL" "$DESTINO"
tamano="$(du -h "$DESTINO" | cut -f1)"
decir "Respaldo listo y comprobado: $ARCHIVO ($tamano)."

# 4: a Spaces, y se comprueba que allá quedó del mismo tamaño.
rclone_spaces copyto "/datos/$ARCHIVO" "$REMOTO/$ARCHIVO" \
    || fallar "No se pudo subir a Spaces (revisa en el .env el nombre del Space, la región y la llave). El respaldo de hoy sí quedó en este servidor: respaldos/$ARCHIVO"
local_bytes="$(stat -c %s "$DESTINO")"
remoto_bytes="$(rclone_spaces size --json "$REMOTO/$ARCHIVO" | sed -n 's/.*"bytes":\([0-9]*\).*/\1/p')"
[[ "$remoto_bytes" == "$local_bytes" ]] \
    || fallar "En Spaces el archivo quedó con otro tamaño ($remoto_bytes en vez de $local_bytes bytes)."
decir "Subido a Spaces: $YUZU_SPACES_BUCKET/$PREFIJO_REMOTO/$ARCHIVO."

# Limpieza: solo después de haber subido bien el de hoy (así nunca se queda sin ninguno).
find "$CARPETA_RESPALDOS" -maxdepth 1 -name 'yuzu-*.sql.gz.gpg' -mtime +"$DIAS_LOCALES" -print -delete \
    | sed 's|.*/|Borrado de este servidor (más de '"$DIAS_LOCALES"' días): |' || true
rclone_spaces delete "$REMOTO" --min-age "${DIAS_EN_SPACES}d" --include 'yuzu-*.sql.gz.gpg'
en_spaces="$(rclone_spaces lsf "$REMOTO" --include 'yuzu-*.sql.gz.gpg' | wc -l)"
decir "En Spaces hay $en_spaces $( ((en_spaces == 1)) && echo respaldo || echo respaldos) (se guardan $DIAS_EN_SPACES días)."

avisar_healthchecks listo "Respaldo $ARCHIVO ($tamano). En Spaces hay $en_spaces."
decir "Listo."
