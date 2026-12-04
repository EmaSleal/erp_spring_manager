#!/usr/bin/env bash
# =============================================================================
# backup-s3.sh — Respaldo diario cifrado de MySQL hacia S3 (pve2_garage)
# (T-076 / ADR-093 §0).
#
# Flujo:
#   1. Ejecuta mysqldump DENTRO del contenedor MySQL con las mismas banderas de
#      database/scripts/backup.sh (--single-transaction --routines --triggers
#      --events --set-gtid-purged=OFF), leyendo la contraseña desde el entorno
#      del propio contenedor en un archivo temporal mode 600 dentro del
#      contenedor (nunca en CLI, logs ni disco del host).
#   2. Comprime con gzip y cifra con `age` usando clave pública (la clave
#      privada nunca existe en el servidor).
#   3. Sube el archivo a S3 (<bucket>/<prefix>/<db>_<YYYYMMDDTHHMMSSZ>.sql.gz.age).
#   4. Verifica en S3 que el objeto existe, no está vacío y coincide en bytes.
#   5. Solo si todo lo anterior tuvo éxito:
#        - Actualiza atómicamente el archivo de estado (si se indicó).
#        - Aplica retención: conserva los 30 respaldos diarios más recientes
#          (el más reciente de cada día UTC) y el primero de cada mes de los
#          últimos 12 meses calendario. Nunca borra el respaldo recién subido.
#
# Nunca copia el volumen mysql_data con tar.
# =============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_s3_common.sh
. "$SCRIPT_DIR/_s3_common.sh"

USAGE="Uso: $(basename "$0") --s3-env-file <ruta> [opciones]

Opciones:
  --s3-env-file <ruta>        Archivo KEY=VALUE (permisos 600) con credenciales S3 (obligatorio)
  --container <nombre>        Contenedor Docker de MySQL (defecto: MYSQL_CONTAINER o whats_orders_mysql)
  --database <nombre>         Base de datos MySQL (defecto: MYSQL_DATABASE o facturas_monrachem)
  --age-recipient <clave>     Clave pública age (age1...); o AGE_RECIPIENT en s3-env-file
  --age-recipient-file <ruta> Archivo con clave pública age; o AGE_RECIPIENT_FILE en s3-env-file
  --state-file <ruta>         Archivo de estado del último respaldo correcto (opcional)
  --now <YYYYMMDDTHHMMSSZ>    Marca UTC simulada (solo pruebas)
  --plan-retention            Modo solo pruebas: lee nombres por stdin y lista los que se borrarían
  -h, --help                  Muestra esta ayuda"

# -----------------------------------------------------------------------------
# Retención pura (sin I/O): recibe por stdin nombres de objetos en S3 y escribe
# por stdout los nombres que deben eliminarse.
# Regla:
#   - Solo evalúa archivos <db>_YYYYMMDDTHHMMSSZ.sql.gz.age (ignora otros).
#   - Conserva el más reciente de los 30 días UTC más recientes.
#   - Conserva el primero (más antiguo) de cada mes en los últimos 12 meses
#     calendario respecto a la fecha de referencia (mes actual + 11 anteriores).
#   - Siempre conserva <keep_always> (el respaldo recién subido).
# -----------------------------------------------------------------------------
plan_retention() {
    local db="$1" ref_stamp="$2" keep_always="${3:-}"
    local ref_year=$((10#${ref_stamp:0:4}))
    local ref_month=$((10#${ref_stamp:4:2}))
    local ref_ym=$((ref_year * 12 + ref_month - 1))

    local -a matched=()
    local name
    while IFS= read -r name || [ -n "$name" ]; do
        [ -n "$name" ] || continue
        if [[ "$name" =~ ^${db}_([0-9]{8}T[0-9]{6}Z)\.sql\.gz\.age$ ]]; then
            matched+=("${BASH_REMATCH[1]}|$name")
        fi
    done

    [ "${#matched[@]}" -gt 0 ] || return 0

    local -a sorted_asc=()
    mapfile -t sorted_asc < <(printf '%s\n' "${matched[@]}" | LC_ALL=C sort)

    declare -A keep=()
    if [ -n "$keep_always" ]; then
        keep["$keep_always"]=1
    fi

    # 1) Regla mensual: primero cronológicamente de cada mes en los últimos 12 meses
    declare -A month_seen=()
    local entry stamp y m ym ym_key diff
    for entry in "${sorted_asc[@]}"; do
        stamp="${entry%%|*}"
        name="${entry#*|}"
        y=$((10#${stamp:0:4}))
        m=$((10#${stamp:4:2}))
        ym=$((y * 12 + m - 1))
        diff=$((ref_ym - ym))
        if [ "$diff" -ge 0 ] && [ "$diff" -lt 12 ]; then
            ym_key="${stamp:0:6}"
            if [ -z "${month_seen[$ym_key]:-}" ]; then
                month_seen["$ym_key"]=1
                keep["$name"]=1
            fi
        fi
    done

    # 2) Regla diaria: el respaldo más reciente de cada uno de los 30 días UTC más recientes
    declare -A day_seen=()
    local days_kept=0 i day_key
    for ((i = ${#sorted_asc[@]} - 1; i >= 0; i--)); do
        entry="${sorted_asc[$i]}"
        stamp="${entry%%|*}"
        name="${entry#*|}"
        day_key="${stamp:0:8}"
        if [ -z "${day_seen[$day_key]:-}" ]; then
            day_seen["$day_key"]=1
            if [ "$days_kept" -lt 30 ]; then
                keep["$name"]=1
                days_kept=$((days_kept + 1))
            fi
        fi
    done

    # Garantía defensiva: nunca proponer borrar todo el conjunto
    if [ "${#keep[@]}" -eq 0 ]; then
        s3_die "la planificación de retención quedó vacía; se aborta el borrado por seguridad"
    fi

    for entry in "${sorted_asc[@]}"; do
        name="${entry#*|}"
        if [ -z "${keep[$name]:-}" ]; then
            printf '%s\n' "$name"
        fi
    done
}

# -----------------------------------------------------------------------------
# Parseo de argumentos
# -----------------------------------------------------------------------------
S3_ENV_FILE=""
CLI_CONTAINER=""
CLI_DATABASE=""
CLI_AGE_RECIPIENT=""
CLI_AGE_RECIPIENT_FILE=""
CLI_STATE_FILE=""
NOW_STAMP=""
PLAN_RETENTION_ONLY=0

while [ $# -gt 0 ]; do
    case "$1" in
        --s3-env-file)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            S3_ENV_FILE="$2"
            shift 2
            ;;
        --container)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            CLI_CONTAINER="$2"
            shift 2
            ;;
        --database)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            CLI_DATABASE="$2"
            shift 2
            ;;
        --age-recipient)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            CLI_AGE_RECIPIENT="$2"
            shift 2
            ;;
        --age-recipient-file)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            CLI_AGE_RECIPIENT_FILE="$2"
            shift 2
            ;;
        --state-file)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            CLI_STATE_FILE="$2"
            shift 2
            ;;
        --now)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            NOW_STAMP="$2"
            shift 2
            ;;
        --plan-retention)
            PLAN_RETENTION_ONLY=1
            shift
            ;;
        -h | --help)
            printf '%s\n' "$USAGE"
            exit 0
            ;;
        *)
            printf 'Error: argumento desconocido: %s\n\n%s\n' "$1" "$USAGE" >&2
            exit 2
            ;;
    esac
done

if [ "$PLAN_RETENTION_ONLY" -eq 1 ]; then
    db_name="${CLI_DATABASE:-facturas_monrachem}"
    s3_validate_db_name "$db_name"
    ref="${NOW_STAMP:-$(date -u +%Y%m%dT%H%M%SZ)}"
    [[ "$ref" =~ ^[0-9]{8}T[0-9]{6}Z$ ]] || s3_die "--now debe tener formato YYYYMMDDTHHMMSSZ"
    plan_retention "$db_name" "$ref" ""
    exit 0
fi

if [ -z "$S3_ENV_FILE" ]; then
    printf 'Error: falta --s3-env-file <ruta>\n\n%s\n' "$USAGE" >&2
    exit 2
fi

s3_load_env_file "$S3_ENV_FILE"
s3_require_config

MYSQL_CONTAINER="${CLI_CONTAINER:-${MYSQL_CONTAINER:-whats_orders_mysql}}"
MYSQL_DATABASE="${CLI_DATABASE:-${MYSQL_DATABASE:-facturas_monrachem}}"
AGE_RECIPIENT="${CLI_AGE_RECIPIENT:-${AGE_RECIPIENT:-}}"
AGE_RECIPIENT_FILE="${CLI_AGE_RECIPIENT_FILE:-${AGE_RECIPIENT_FILE:-}}"
STATE_FILE="${CLI_STATE_FILE:-${STATE_FILE:-}}"

s3_validate_container_name "$MYSQL_CONTAINER"
s3_validate_db_name "$MYSQL_DATABASE"

AGE_BIN="${AGE_BIN:-age}"
RCLONE_BIN="${RCLONE_BIN:-rclone}"
s3_require_bin docker gzip sha256sum "$AGE_BIN" "$RCLONE_BIN"

AGE_ARGS=()
if [ -n "$AGE_RECIPIENT" ]; then
    [[ "$AGE_RECIPIENT" == age1* ]] || s3_die "AGE_RECIPIENT no parece una clave pública age (age1...)"
    AGE_ARGS=(-r "$AGE_RECIPIENT")
elif [ -n "$AGE_RECIPIENT_FILE" ]; then
    [ -f "$AGE_RECIPIENT_FILE" ] && [ -r "$AGE_RECIPIENT_FILE" ] || s3_die "no se puede leer AGE_RECIPIENT_FILE: $AGE_RECIPIENT_FILE"
    grep -q '^age1' "$AGE_RECIPIENT_FILE" || s3_die "AGE_RECIPIENT_FILE no contiene una clave pública age (age1...)"
    AGE_ARGS=(-R "$AGE_RECIPIENT_FILE")
else
    s3_die "debe indicar clave pública age mediante --age-recipient, --age-recipient-file o en s3-env-file"
fi

STAMP="${NOW_STAMP:-$(date -u +%Y%m%dT%H%M%SZ)}"
[[ "$STAMP" =~ ^[0-9]{8}T[0-9]{6}Z$ ]] || s3_die "--now debe tener formato YYYYMMDDTHHMMSSZ"

FILE_NAME="${MYSQL_DATABASE}_${STAMP}.sql.gz.age"
REMOTE_DIR="$(s3_remote_path)"
REMOTE_OBJ="$(s3_remote_path "$FILE_NAME")"

TMP_DIR=""
cleanup() {
    if [ -n "$TMP_DIR" ] && [ -d "$TMP_DIR" ]; then
        rm -rf -- "$TMP_DIR"
    fi
}
trap cleanup EXIT
trap 'cleanup; trap - EXIT; exit 130' INT
trap 'cleanup; trap - EXIT; exit 143' TERM

umask 077
TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/erp-mysql-backup.XXXXXX")"
OUT_FILE="$TMP_DIR/$FILE_NAME"

# -----------------------------------------------------------------------------
# 1. mysqldump dentro del contenedor MySQL | gzip | age
#    La contraseña nunca sale del contenedor ni aparece en argumentos de proceso.
# -----------------------------------------------------------------------------
s3_log "Iniciando respaldo de $MYSQL_CONTAINER/$MYSQL_DATABASE -> $S3_BUCKET/$S3_PREFIX/$FILE_NAME"

# shellcheck disable=SC2016
CONTAINER_DUMP_CMD='
set -eu
[ -n "${MYSQL_ROOT_PASSWORD:-}" ] || { echo "MYSQL_ROOT_PASSWORD no definida en el contenedor" >&2; exit 1; }
cnf="$(mktemp /tmp/erp-dump.XXXXXX.cnf)"
trap '\''rm -f "$cnf"'\'' EXIT INT TERM
chmod 600 "$cnf"
escaped_pw="$(printf "%s" "$MYSQL_ROOT_PASSWORD" | sed "s/\\\\/\\\\\\\\/g; s/\"/\\\\\"/g")"
printf "[client]\nuser=\"root\"\npassword=\"%s\"\n" "$escaped_pw" > "$cnf"
args="--single-transaction --routines --triggers --events"
if mysqldump --help 2>/dev/null | grep -q -- "--set-gtid-purged"; then
    args="$args --set-gtid-purged=OFF"
fi
# shellcheck disable=SC2086
mysqldump --defaults-extra-file="$cnf" $args "$1"
'

docker exec "$MYSQL_CONTAINER" sh -c "$CONTAINER_DUMP_CMD" _ "$MYSQL_DATABASE" \
    | gzip -c \
    | "$AGE_BIN" "${AGE_ARGS[@]}" -o "$OUT_FILE"

[ -s "$OUT_FILE" ] || s3_die "el archivo cifrado resultó vacío"
LOCAL_SIZE="$(stat -c '%s' "$OUT_FILE" 2> /dev/null || stat -f '%z' "$OUT_FILE")"
[ "$LOCAL_SIZE" -gt 0 ] || s3_die "el tamaño local del respaldo es 0"
LOCAL_SHA256="$(sha256sum "$OUT_FILE" | awk '{print $1}')"

# -----------------------------------------------------------------------------
# 2. Subida a S3 y verificación de tamaño remoto
# -----------------------------------------------------------------------------
s3_log "Subiendo respaldo cifrado (${LOCAL_SIZE} bytes) a $S3_BUCKET/$S3_PREFIX/$FILE_NAME"
s3_rclone copyto --retries 3 --low-level-retries 5 "$OUT_FILE" "$REMOTE_OBJ"

REMOTE_SIZE="$(s3_rclone lsjson --files-only --no-modtime --no-mimetype "$REMOTE_OBJ" \
    | grep -o '"Size":[[:space:]]*[0-9]\+' | head -n 1 | grep -o '[0-9]\+' || true)"

if [ -z "$REMOTE_SIZE" ] || [ "$REMOTE_SIZE" -le 0 ] || [ "$REMOTE_SIZE" -ne "$LOCAL_SIZE" ]; then
    s3_die "verificación remota fallida: tamaño local=${LOCAL_SIZE}, remoto=${REMOTE_SIZE:-ausente}"
fi
s3_log "Verificación remota correcta (${REMOTE_SIZE} bytes, sha256=${LOCAL_SHA256})"

# -----------------------------------------------------------------------------
# 3. Archivo de estado (solo tras verificación exitosa; escritura atómica)
# -----------------------------------------------------------------------------
if [ -n "$STATE_FILE" ]; then
    state_dir="$(dirname "$STATE_FILE")"
    mkdir -p -- "$state_dir"
    tmp_state="$(mktemp "$state_dir/.state.XXXXXX")"
    {
        printf 'STATUS=OK\n'
        printf 'LAST_SUCCESS_UTC=%s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
        printf 'BACKUP_STAMP_UTC=%s\n' "$STAMP"
        printf 'OBJECT=%s/%s\n' "$S3_PREFIX" "$FILE_NAME"
        printf 'BUCKET=%s\n' "$S3_BUCKET"
        printf 'SIZE_BYTES=%s\n' "$REMOTE_SIZE"
        printf 'SHA256=%s\n' "$LOCAL_SHA256"
        printf 'DATABASE=%s\n' "$MYSQL_DATABASE"
    } > "$tmp_state"
    chmod 644 "$tmp_state"
    mv -f -- "$tmp_state" "$STATE_FILE"
fi

# -----------------------------------------------------------------------------
# 4. Retención (solo tras subida y verificación exitosas)
# -----------------------------------------------------------------------------
EXISTING_LIST="$(s3_rclone lsf --files-only "$REMOTE_DIR")"
mapfile -t TO_DELETE < <(printf '%s\n' "$EXISTING_LIST" | plan_retention "$MYSQL_DATABASE" "$STAMP" "$FILE_NAME")

deleted=0
for old_name in "${TO_DELETE[@]}"; do
    [ -n "$old_name" ] || continue
    s3_log "Retención: eliminando respaldo expirado $S3_PREFIX/$old_name"
    s3_rclone deletefile "$(s3_remote_path "$old_name")"
    deleted=$((deleted + 1))
done

s3_log "Respaldo completado: $S3_PREFIX/$FILE_NAME (${REMOTE_SIZE} bytes; eliminados por retención: $deleted)"
