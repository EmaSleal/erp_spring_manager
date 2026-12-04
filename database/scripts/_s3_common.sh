# shellcheck shell=bash
# =============================================================================
# _s3_common.sh — configuración S3 (rclone) y utilidades compartidas por
# backup-s3.sh y restore-s3.sh (T-076 / ADR-093). Se incluye con `source`.
#
# Reglas:
#   * El archivo de entorno S3 debe existir, ser legible y no tener permisos
#     para grupo ni otros (solo 600 o 400).
#   * Se lee como KEY=VALUE sin ejecutarlo (nunca `source`).
#   * Las credenciales S3 nunca se pasan en argumentos de línea de comandos ni
#     se escriben en archivos de configuración de rclone en disco.
# =============================================================================

shopt -s inherit_errexit

s3_die() {
    printf 'Error: %s\n' "$*" >&2
    exit 1
}

s3_log() {
    printf '[%s] %s\n' "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$*"
}

s3_require_bin() {
    local bin
    for bin in "$@"; do
        command -v "$bin" > /dev/null 2>&1 || s3_die "no se encontró '$bin' en el PATH"
    done
}

# s3_check_env_perms <ruta>: rechaza archivos accesibles por grupo u otros.
s3_check_env_perms() {
    local file="$1" perms
    [ -f "$file" ] && [ -r "$file" ] || s3_die "no se puede leer el archivo S3 env: $file"
    if stat -c '%a' "$file" > /dev/null 2>&1; then
        perms="$(stat -c '%a' "$file")"
    else
        perms="$(stat -f '%Lp' "$file")"
    fi
    case "$perms" in
        600 | 400) ;;
        *) s3_die "permisos inseguros en $file ($perms); debe ser 600 o 400 (chmod 600 $file)" ;;
    esac
}

# s3_load_env_file <ruta>: carga solo claves permitidas desde KEY=VALUE.
s3_load_env_file() {
    local file="$1" line key value lineno=0
    [ -n "$file" ] || s3_die "--s3-env-file requiere una ruta"
    s3_check_env_perms "$file"
    while IFS= read -r line || [ -n "$line" ]; do
        lineno=$((lineno + 1))
        line="${line%$'\r'}"
        line="${line#"${line%%[![:space:]]*}"}"
        case "$line" in
            '' | '#'*) continue ;;
        esac
        line="${line#export }"
        if [[ ! "$line" =~ ^([A-Za-z_][A-Za-z0-9_]*)=(.*)$ ]]; then
            s3_die "$file:$lineno: línea no válida (se espera KEY=VALUE)"
        fi
        key="${BASH_REMATCH[1]}"
        value="${BASH_REMATCH[2]}"
        case "$key" in
            S3_ENDPOINT | S3_BUCKET | S3_REGION | S3_PREFIX | S3_ACCESS_KEY_ID | S3_SECRET_ACCESS_KEY \
                | S3_FORCE_PATH_STYLE | S3_PROVIDER | S3_SIGN_ACCEPT_ENCODING \
                | AGE_RECIPIENT | AGE_RECIPIENT_FILE \
                | MYSQL_CONTAINER | MYSQL_DATABASE | STATE_FILE) ;;
            *) continue ;;
        esac
        if [[ "$value" =~ ^\"(.*)\"$ ]] || [[ "$value" =~ ^\'(.*)\'$ ]]; then
            value="${BASH_REMATCH[1]}"
        fi
        printf -v "$key" '%s' "$value"
    done < "$file"
}

# s3_require_config: valida las claves S3 obligatorias y normaliza prefijo/región.
s3_require_config() {
    local missing=() var
    for var in S3_ENDPOINT S3_BUCKET S3_ACCESS_KEY_ID S3_SECRET_ACCESS_KEY; do
        [ -n "${!var:-}" ] || missing+=("$var")
    done
    if [ "${#missing[@]}" -gt 0 ]; then
        s3_die "faltan variables S3 obligatorias: ${missing[*]}"
    fi
    S3_REGION="${S3_REGION:-us-east-1}"
    S3_PROVIDER="${S3_PROVIDER:-Other}"
    S3_FORCE_PATH_STYLE="${S3_FORCE_PATH_STYLE:-true}"
    S3_SIGN_ACCEPT_ENCODING="${S3_SIGN_ACCEPT_ENCODING:-false}"
    S3_PREFIX="${S3_PREFIX:-erp/mysql}"
    # quitar barras sobrantes al inicio y al final
    S3_PREFIX="${S3_PREFIX#/}"
    S3_PREFIX="${S3_PREFIX%/}"
    [ -n "$S3_PREFIX" ] || s3_die "S3_PREFIX no puede estar vacío"
    [[ "$S3_BUCKET" =~ ^[A-Za-z0-9._-]+$ ]] || s3_die "S3_BUCKET inválido: $S3_BUCKET"
}

# s3_rclone <args...>: ejecuta rclone con remoto en memoria (sin archivo rclone.conf).
# Nota: --s3-sign-accept-encoding=false es necesario cuando S3 pasa por Cloudflare/Garage
# (Cloudflare reescribe Accept-Encoding y rompería la firma SigV4).
s3_rclone() {
    RCLONE_CONFIG="/dev/null" \
    RCLONE_CONFIG_ERPBK_TYPE="s3" \
    RCLONE_CONFIG_ERPBK_PROVIDER="$S3_PROVIDER" \
    RCLONE_CONFIG_ERPBK_ACCESS_KEY_ID="$S3_ACCESS_KEY_ID" \
    RCLONE_CONFIG_ERPBK_SECRET_ACCESS_KEY="$S3_SECRET_ACCESS_KEY" \
    RCLONE_CONFIG_ERPBK_ENDPOINT="$S3_ENDPOINT" \
    RCLONE_CONFIG_ERPBK_REGION="$S3_REGION" \
    RCLONE_CONFIG_ERPBK_FORCE_PATH_STYLE="$S3_FORCE_PATH_STYLE" \
    RCLONE_CONFIG_ERPBK_NO_CHECK_BUCKET="true" \
    RCLONE_CONFIG_ERPBK_UPLOAD_CUTOFF="50M" \
    RCLONE_CONFIG_ERPBK_CHUNK_SIZE="50M" \
    "${RCLONE_BIN:-rclone}" --s3-sign-accept-encoding="$S3_SIGN_ACCEPT_ENCODING" "$@"
}

# s3_remote_path <nombre_archivo>: devuelve la ruta rclone erpbk:<bucket>/<prefix>/<archivo>
s3_remote_path() {
    local name="${1:-}"
    if [ -n "$name" ]; then
        printf 'erpbk:%s/%s/%s' "$S3_BUCKET" "$S3_PREFIX" "$name"
    else
        printf 'erpbk:%s/%s' "$S3_BUCKET" "$S3_PREFIX"
    fi
}

# s3_validate_db_name <nombre>: valida caracteres seguros del nombre de base de datos.
s3_validate_db_name() {
    local db="$1"
    [[ "$db" =~ ^[A-Za-z0-9_$-]+$ ]] || s3_die "nombre de base de datos inválido: $db"
}

# s3_validate_container_name <nombre>: valida caracteres seguros de contenedor Docker.
s3_validate_container_name() {
    local c="$1"
    [[ "$c" =~ ^[A-Za-z0-9][A-Za-z0-9_.-]*$ ]] || s3_die "nombre de contenedor inválido: $c"
}
