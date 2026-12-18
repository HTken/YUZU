# shellcheck shell=bash disable=SC2034
# (SC2034: las variables de aquí las usan los scripts que cargan este archivo.)
# Lo que comparten respaldo.sh, probar-restauracion.sh y restaurar-produccion.sh. No se corre solo: lo cargan ellos.
#
# Lee el .env de la carpeta del proyecto (el mismo de docker compose) y deja listas:
#   - la carpeta de los respaldos locales (respaldos/, que no se sube a GitHub),
#   - la conexión con DigitalOcean Spaces (con rclone, que corre en un contenedor: no hay que instalar nada),
#   - el aviso a Healthchecks.io.
# Nunca escribe una clave en pantalla ni en el log.

set -Eeuo pipefail

PROYECTO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROYECTO"

CARPETA_RESPALDOS="$PROYECTO/respaldos"
BASE_DE_DATOS="yuzu_saas"
PREFIJO_REMOTO="yuzu"          # carpeta dentro del Space
IMAGEN_RCLONE="rclone/rclone:1"
IMAGEN_MYSQL="mysql:8.0"       # la misma que usa docker-compose.yml

# Mensajes con la hora de Lima, para leer el log sin hacer cuentas.
decir() { printf '%s  %s\n' "$(TZ=America/Lima date '+%Y-%m-%d %H:%M:%S')" "$*"; }
ULTIMO_ERROR=""
fallar() { ULTIMO_ERROR="$*"; decir "ERROR: $*" >&2; exit 1; }

cargar_env() {
    [[ -f "$PROYECTO/.env" ]] || fallar "No encuentro el archivo .env en $PROYECTO (cópialo de .env.example y rellénalo)."
    # El .env usa comillas simples (ver .env.example), que bash lee igual que Docker Compose.
    set -a
    # shellcheck disable=SC1091
    . "$PROYECTO/.env"
    set +a
}

requerir() {
    local falta=()
    for nombre in "$@"; do
        [[ -n "${!nombre:-}" ]] || falta+=("$nombre")
    done
    if ((${#falta[@]} > 0)); then
        fallar "Faltan en el .env: ${falta[*]}. Escríbelas (entre comillas simples) y vuelve a correr el script."
    fi
}

revisar_herramientas() {
    command -v docker >/dev/null || fallar "No encuentro docker."
    command -v gpg >/dev/null || fallar "No encuentro gpg (el que cifra los respaldos). Instálalo con: sudo apt install gnupg"
    command -v gzip >/dev/null || fallar "No encuentro gzip."
    command -v curl >/dev/null || fallar "No encuentro curl."
}

revisar_frase() {
    requerir YUZU_RESPALDO_FRASE
    ((${#YUZU_RESPALDO_FRASE} >= 20)) \
        || fallar "YUZU_RESPALDO_FRASE debe tener al menos 20 caracteres (una frase larga que recuerdes)."
}

# Spaces (o cualquier servicio compatible con S3, si YUZU_SPACES_ENDPOINT apunta a otro).
configurar_spaces() {
    requerir YUZU_SPACES_KEY YUZU_SPACES_SECRET YUZU_SPACES_BUCKET
    if [[ -n "${YUZU_SPACES_ENDPOINT:-}" ]]; then
        SPACES_ENDPOINT="$YUZU_SPACES_ENDPOINT"
        SPACES_PROVEEDOR="Other"
    else
        SPACES_ENDPOINT="https://${YUZU_SPACES_REGION:-nyc3}.digitaloceanspaces.com"
        SPACES_PROVEEDOR="DigitalOcean"
    fi
    REMOTO="spaces:${YUZU_SPACES_BUCKET}/${PREFIJO_REMOTO}"
}

# rclone en un contenedor que solo ve la carpeta de respaldos. Las llaves pasan como variables de entorno (no
# aparecen en la línea de comandos ni en el log). Los archivos que baja quedan a nombre de quien corre el script.
rclone_spaces() {
    mkdir -p "$CARPETA_RESPALDOS"
    RCLONE_CONFIG_SPACES_ACCESS_KEY_ID="$YUZU_SPACES_KEY" \
    RCLONE_CONFIG_SPACES_SECRET_ACCESS_KEY="$YUZU_SPACES_SECRET" \
    docker run --rm --user "$(id -u):$(id -g)" \
        -e RCLONE_CONFIG_SPACES_TYPE=s3 \
        -e RCLONE_CONFIG_SPACES_PROVIDER="$SPACES_PROVEEDOR" \
        -e RCLONE_CONFIG_SPACES_ENDPOINT="$SPACES_ENDPOINT" \
        -e RCLONE_CONFIG_SPACES_ACCESS_KEY_ID \
        -e RCLONE_CONFIG_SPACES_SECRET_ACCESS_KEY \
        -e RCLONE_CONFIG_SPACES_ACL=private \
        -e RCLONE_CONFIG_SPACES_NO_CHECK_BUCKET=true \
        -e RCLONE_CONFIG=/tmp/rclone.conf \
        -v "$CARPETA_RESPALDOS":/datos \
        "$IMAGEN_RCLONE" --log-level ERROR \
        --contimeout 20s --timeout 5m --retries 2 --low-level-retries 2 "$@"
}

# Healthchecks.io: "inicio", "listo" o "falló". Si no hay URL configurada, no hace nada. Un aviso que no llega
# nunca hace fallar al respaldo (el respaldo importa más que el aviso).
avisar_healthchecks() {
    local que="$1" texto="${2:-}"
    [[ -n "${YUZU_HEALTHCHECKS_URL:-}" ]] || return 0
    local url="${YUZU_HEALTHCHECKS_URL%/}"
    case "$que" in
        inicio) url="$url/start" ;;
        falla) url="$url/fail" ;;
    esac
    curl -fsS -m 10 --retry 3 --data-raw "$texto" "$url" >/dev/null 2>&1 \
        || decir "Aviso: no se pudo avisar a Healthchecks.io ($que). El respaldo no depende de eso."
}

# Cifra lo que entra (ya comprimido) con la frase del .env. La frase va por un descriptor de archivo, no por la línea
# de comandos (así no se ve en la lista de procesos del servidor).
cifrar() {
    gpg --batch --yes --quiet --pinentry-mode loopback --passphrase-fd 3 \
        --symmetric --cipher-algo AES256 --compress-algo none "$@" 3<<<"$YUZU_RESPALDO_FRASE"
}

descifrar() {
    gpg --batch --quiet --pinentry-mode loopback --passphrase-fd 3 --decrypt "$@" 3<<<"$YUZU_RESPALDO_FRASE"
}

# mysqldump dentro del contenedor de MySQL, con la clave que ese contenedor ya tiene (no pasa por aquí).
volcar_base() {
    docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump -uroot \
        --single-transaction --quick --routines --triggers --events --hex-blob \
        --set-gtid-purged=OFF --no-tablespaces --default-character-set=utf8mb4 \
        --databases '"$BASE_DE_DATOS"
}

# Una consulta a la base de producción, sin encabezados.
consultar_produccion() {
    docker compose exec -T mysql sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot -N -B '"$BASE_DE_DATOS" <<<"$1"
}
