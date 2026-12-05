#!/usr/bin/env bash
# =============================================================================
# restore-s3.sh — Descarga, descifra y restaura un respaldo MySQL desde S3
# (T-076 / ADR-093 §0).
#
# Seguridad:
#   * Exige indicar explícitamente --mysql-container <nombre> (sin defecto).
#   * Se NIEGA a ejecutarse contra el contenedor de producción
#     (whats_orders_mysql) salvo que se pase explícitamente --allow-production.
#   * La clave privada de age se entrega en el momento (--age-identity <ruta>)
#     y nunca se almacena en el servidor ni en el archivo S3 env.
#   * Valida integridad gzip antes de tocar la base destino.
#   * Borra todos los archivos temporales al salir (EXIT/INT/TERM).
# =============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_s3_common.sh
. "$SCRIPT_DIR/_s3_common.sh"

PROD_CONTAINER_NAME="whats_orders_mysql"

USAGE="Uso: $(basename "$0") --age-identity <clave.key> --mysql-container <contenedor> [opciones]

Opciones obligatorias:
  --age-identity <ruta>       Archivo de clave privada age (provisto en el momento)
  --mysql-container <nombre>  Contenedor Docker MySQL destino (sin valor por defecto)

Origen del respaldo (una de estas opciones):
  --s3-env-file <ruta> + --object <archivo>  Descarga ese objeto desde S3_PREFIX
  --s3-env-file <ruta> + --latest            Descarga el respaldo más reciente del prefijo en S3
  --local-file <ruta>                        Restaura un archivo .sql.gz.age ya descargado localmente (no requiere --s3-env-file)

Opciones adicionales:
  --database <nombre>         Base destino en MySQL (defecto: MYSQL_DATABASE o facturas_monrachem)
  --source-database <nombre>  Prefijo de nombre del archivo en S3 al usar --latest (defecto: igual a --database)
  --create-database           Crea la base destino (IF NOT EXISTS, utf8mb4) antes de restaurar
  --allow-production          Requerida explícitamente si --mysql-container es ${PROD_CONTAINER_NAME}
  -h, --help                  Muestra esta ayuda"

S3_ENV_FILE=""
AGE_IDENTITY=""
TARGET_CONTAINER=""
TARGET_DATABASE=""
SOURCE_DATABASE=""
OBJECT_NAME=""
LOCAL_FILE=""
USE_LATEST=0
CREATE_DB=0
ALLOW_PROD=0

while [ $# -gt 0 ]; do
    case "$1" in
        --s3-env-file)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            S3_ENV_FILE="$2"
            shift 2
            ;;
        --age-identity | -i)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            AGE_IDENTITY="$2"
            shift 2
            ;;
        --mysql-container)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            TARGET_CONTAINER="$2"
            shift 2
            ;;
        --database)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            TARGET_DATABASE="$2"
            shift 2
            ;;
        --source-database)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            SOURCE_DATABASE="$2"
            shift 2
            ;;
        --object)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            OBJECT_NAME="$2"
            shift 2
            ;;
        --local-file)
            [ $# -ge 2 ] || { printf '%s\n' "$USAGE" >&2; exit 2; }
            LOCAL_FILE="$2"
            shift 2
            ;;
        --latest)
            USE_LATEST=1
            shift
            ;;
        --create-database)
            CREATE_DB=1
            shift
            ;;
        --allow-production)
            ALLOW_PROD=1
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

[ -n "$AGE_IDENTITY" ] || { printf 'Error: falta --age-identity\n\n%s\n' "$USAGE" >&2; exit 2; }
[ -n "$TARGET_CONTAINER" ] || { printf 'Error: falta --mysql-container\n\n%s\n' "$USAGE" >&2; exit 2; }

src_count=0
[ -n "$OBJECT_NAME" ] && src_count=$((src_count + 1))
[ "$USE_LATEST" -eq 1 ] && src_count=$((src_count + 1))
[ -n "$LOCAL_FILE" ] && src_count=$((src_count + 1))
if [ "$src_count" -ne 1 ]; then
    printf 'Error: debe indicar exactamente uno de --object, --latest o --local-file\n\n%s\n' "$USAGE" >&2
    exit 2
fi
if [ -z "$LOCAL_FILE" ] && [ -z "$S3_ENV_FILE" ]; then
    printf 'Error: falta --s3-env-file para descargar desde S3\n\n%s\n' "$USAGE" >&2
    exit 2
fi

s3_validate_container_name "$TARGET_CONTAINER"

# Barrera obligatoria contra sobrescritura accidental de producción
if [ "$TARGET_CONTAINER" = "$PROD_CONTAINER_NAME" ] && [ "$ALLOW_PROD" -ne 1 ]; then
    s3_die "se niega a restaurar en el contenedor de producción ($PROD_CONTAINER_NAME) sin la bandera explícita --allow-production"
fi

[ -f "$AGE_IDENTITY" ] && [ -r "$AGE_IDENTITY" ] || s3_die "no se puede leer la clave privada age: $AGE_IDENTITY"

AGE_BIN="${AGE_BIN:-age}"
RCLONE_BIN="${RCLONE_BIN:-rclone}"

if [ -n "$LOCAL_FILE" ]; then
    [ -f "$LOCAL_FILE" ] && [ -r "$LOCAL_FILE" ] && [ -s "$LOCAL_FILE" ] || s3_die "no se puede leer o está vacío --local-file: $LOCAL_FILE"
    TARGET_DATABASE="${TARGET_DATABASE:-facturas_monrachem}"
    s3_validate_db_name "$TARGET_DATABASE"
    s3_require_bin docker gzip "$AGE_BIN"
else
    s3_load_env_file "$S3_ENV_FILE"
    s3_require_config
    TARGET_DATABASE="${TARGET_DATABASE:-${MYSQL_DATABASE:-facturas_monrachem}}"
    SOURCE_DATABASE="${SOURCE_DATABASE:-$TARGET_DATABASE}"
    s3_validate_db_name "$TARGET_DATABASE"
    s3_validate_db_name "$SOURCE_DATABASE"
    s3_require_bin docker gzip "$AGE_BIN" "$RCLONE_BIN"

    if [ "$USE_LATEST" -eq 1 ]; then
        REMOTE_DIR="$(s3_remote_path)"
        OBJECT_NAME="$(s3_rclone lsf --files-only "$REMOTE_DIR" \
            | grep -E "^${SOURCE_DATABASE}_[0-9]{8}T[0-9]{6}Z\.sql\.gz\.age$" \
            | LC_ALL=C sort | tail -n 1 || true)"
        [ -n "$OBJECT_NAME" ] || s3_die "no se encontraron respaldos para '$SOURCE_DATABASE' en $S3_BUCKET/$S3_PREFIX/"
    else
        OBJECT_NAME="${OBJECT_NAME##*/}"
        [[ "$OBJECT_NAME" == *.sql.gz.age ]] || s3_die "el objeto debe terminar en .sql.gz.age: $OBJECT_NAME"
    fi
    REMOTE_OBJ="$(s3_remote_path "$OBJECT_NAME")"
fi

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
TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/erp-mysql-restore.XXXXXX")"
GZ_FILE="$TMP_DIR/dump.sql.gz"

if [ -n "$LOCAL_FILE" ]; then
    ENC_FILE="$LOCAL_FILE"
    s3_log "Usando respaldo cifrado local: $ENC_FILE"
else
    ENC_FILE="$TMP_DIR/$OBJECT_NAME"
    s3_log "Descargando $S3_BUCKET/$S3_PREFIX/$OBJECT_NAME"
    s3_rclone copyto --retries 3 --low-level-retries 5 "$REMOTE_OBJ" "$ENC_FILE"
    [ -s "$ENC_FILE" ] || s3_die "el objeto descargado está vacío"
fi

s3_log "Descifrando con age y verificando integridad gzip"
"$AGE_BIN" -d -i "$AGE_IDENTITY" -o "$GZ_FILE" "$ENC_FILE"
gzip -t "$GZ_FILE"

# shellcheck disable=SC2016
CONTAINER_MYSQL_CMD='
set -eu
[ -n "${MYSQL_ROOT_PASSWORD:-}" ] || { echo "MYSQL_ROOT_PASSWORD no definida en el contenedor" >&2; exit 1; }
cnf="$(mktemp /tmp/erp-restore.XXXXXX.cnf)"
trap '\''rm -f "$cnf"'\'' EXIT INT TERM
chmod 600 "$cnf"
escaped_pw="$(printf "%s" "$MYSQL_ROOT_PASSWORD" | sed "s/\\\\/\\\\\\\\/g; s/\"/\\\\\"/g")"
printf "[client]\nuser=\"root\"\npassword=\"%s\"\n" "$escaped_pw" > "$cnf"
db="$1"
create_db="$2"
if [ "$create_db" = "1" ]; then
    mysql --defaults-extra-file="$cnf" -e "CREATE DATABASE IF NOT EXISTS \`$db\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;"
fi
mysql --defaults-extra-file="$cnf" "$db"
'

s3_log "Restaurando en contenedor '$TARGET_CONTAINER', base '$TARGET_DATABASE'"
gzip -dc "$GZ_FILE" | docker exec -i "$TARGET_CONTAINER" sh -c "$CONTAINER_MYSQL_CMD" _ "$TARGET_DATABASE" "$CREATE_DB"

# Verificación rápida posterior a la restauración (solo conteo de metadatos)
# shellcheck disable=SC2016
CONTAINER_VERIFY_CMD='
set -eu
cnf="$(mktemp /tmp/erp-verify.XXXXXX.cnf)"
trap '\''rm -f "$cnf"'\'' EXIT INT TERM
chmod 600 "$cnf"
escaped_pw="$(printf "%s" "$MYSQL_ROOT_PASSWORD" | sed "s/\\\\/\\\\\\\\/g; s/\"/\\\\\"/g")"
printf "[client]\nuser=\"root\"\npassword=\"%s\"\n" "$escaped_pw" > "$cnf"
mysql --defaults-extra-file="$cnf" -N -e "
  SELECT CONCAT('\''tablas='\'', COUNT(*)) FROM information_schema.TABLES WHERE TABLE_SCHEMA = '\''$1'\'';
  SELECT CONCAT('\''procedimientos='\'', COUNT(*)) FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = '\''$1'\'';
  SELECT CONCAT('\''triggers='\'', COUNT(*)) FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA = '\''$1'\'';
"
'
SUMMARY="$(docker exec "$TARGET_CONTAINER" sh -c "$CONTAINER_VERIFY_CMD" _ "$TARGET_DATABASE" | paste -sd ', ' -)"
s3_log "Restauración completada en $TARGET_CONTAINER/$TARGET_DATABASE ($SUMMARY)"
