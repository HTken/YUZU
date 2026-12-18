#!/usr/bin/env bash
# Deja programados en el servidor (con cron, el "despertador" de Linux):
#   - el respaldo, todos los días a las 3:00 a. m. de Lima;
#   - la prueba de restauración, el día 1 de cada mes a las 4:00 a. m. de Lima.
# Se puede correr las veces que quieras: no duplica nada. Con --quitar, los saca.
#
# Uso: scripts/programar-respaldos.sh            (con el usuario del servidor que usa docker, no con root)
#      scripts/programar-respaldos.sh --quitar

set -Eeuo pipefail

PROYECTO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MARCA="# yuzu-respaldos"

command -v crontab >/dev/null || { echo "No encuentro crontab. Instálalo con: sudo apt install cron"; exit 1; }
docker info >/dev/null 2>&1 || { echo "Este usuario no puede usar docker. Corre el script con el usuario que levanta YUZU."; exit 1; }

actual="$(crontab -l 2>/dev/null | grep -vF "$MARCA" || true)"

if [[ "${1:-}" == "--quitar" ]]; then
    printf '%s\n' "$actual" | sed '/^$/d' | crontab -
    echo "Listo: se quitaron los respaldos programados de YUZU."
    exit 0
fi

# cron usa la hora del servidor. Los Droplets vienen en UTC, y Lima es UTC-5 (sin horario de verano).
if [[ "$(date +%z)" == "+0000" ]]; then
    HORA_RESPALDO=8; HORA_PRUEBA=9
else
    echo "Ojo: este servidor no está en hora UTC ($(date +%Z)). Programo a las 3:00 y 4:00 de la hora del servidor."
    HORA_RESPALDO=3; HORA_PRUEBA=4
fi

mkdir -p "$PROYECTO/respaldos"
chmod 700 "$PROYECTO/respaldos"
nuevo="$(printf '%s\n%s\n%s\n' \
    "$actual" \
    "0 $HORA_RESPALDO * * * $PROYECTO/scripts/respaldo.sh >> $PROYECTO/respaldos/respaldo.log 2>&1 $MARCA" \
    "0 $HORA_PRUEBA 1 * * $PROYECTO/scripts/probar-restauracion.sh >> $PROYECTO/respaldos/prueba-restauracion.log 2>&1 $MARCA" \
    | sed '/^$/d')"
printf '%s\n' "$nuevo" | crontab -

echo "Listo. Quedó programado:"
crontab -l | grep -F "$MARCA" | sed 's/^/  /'
echo
echo "El respaldo corre todos los días a las 3:00 a. m. de Lima y la prueba el día 1 de cada mes a las 4:00 a. m."
echo "Lo que pasa queda anotado en respaldos/respaldo.log y respaldos/prueba-restauracion.log."
