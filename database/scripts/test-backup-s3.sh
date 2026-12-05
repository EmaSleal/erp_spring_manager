#!/usr/bin/env bash
# =============================================================================
# test-backup-s3.sh — Pruebas automatizadas (unitarias + E2E) de backup-s3.sh
# y restore-s3.sh sin tocar producción (T-076 / ADR-093 §0).
#
# Uso:
#   bash database/scripts/test-backup-s3.sh            # unitarias + E2E (requiere docker y rclone)
#   bash database/scripts/test-backup-s3.sh --unit-only # solo pruebas unitarias (sin Docker)
#
# Contenedores desechables (todos con --tmpfs y borrados en trap EXIT):
#   - t076-test-mysql-src (mysql:8.0.32)
#   - t076-test-mysql-dst (mysql:8.0.32)
#   - t076-test-age       (solo si `age` no está instalado en el host)
# Servidor S3 local (SigV4 sobre 127.0.0.1, borrado en trap EXIT):
#   - `rclone serve s3` sobre un directorio temporal (mismo proveedor `Other`
#     y path-style que Garage S3 en producción).
# =============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
BACKUP_SH="$SCRIPT_DIR/backup-s3.sh"
RESTORE_SH="$SCRIPT_DIR/restore-s3.sh"

UNIT_ONLY=0
if [ "${1:-}" = "--unit-only" ]; then
    UNIT_ONLY=1
fi

PASS=0
FAIL=0
pass() {
    PASS=$((PASS + 1))
    printf '  [OK] %s\n' "$1"
}
fail() {
    FAIL=$((FAIL + 1))
    printf '  [FAIL] %s\n' "$1" >&2
    exit 1
}

assert_eq() {
    local actual="$1" expected="$2" msg="$3"
    if [ "$actual" = "$expected" ]; then
        pass "$msg"
    else
        fail "$msg (esperado='$expected', actual='$actual')"
    fi
}

assert_contains() {
    local haystack="$1" needle="$2" msg="$3"
    if printf '%s\n' "$haystack" | grep -Fxq "$needle"; then
        pass "$msg"
    else
        fail "$msg (no se encontró '$needle')"
    fi
}

assert_not_contains() {
    local haystack="$1" needle="$2" msg="$3"
    if printf '%s\n' "$haystack" | grep -Fxq "$needle"; then
        fail "$msg (se encontró inesperadamente '$needle')"
    else
        pass "$msg"
    fi
}

TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/t076-test.XXXXXX")"
CONTAINERS_STARTED=()
S3_SERVER_PID=""

cleanup() {
    if [ -n "$S3_SERVER_PID" ] && kill -0 "$S3_SERVER_PID" 2> /dev/null; then
        kill "$S3_SERVER_PID" 2> /dev/null || true
        wait "$S3_SERVER_PID" 2> /dev/null || true
    fi
    local c
    for c in "${CONTAINERS_STARTED[@]:-}"; do
        [ -n "$c" ] && docker rm -f "$c" > /dev/null 2>&1 || true
    done
    if [ -n "$TMP_DIR" ] && [ -d "$TMP_DIR" ]; then
        rm -rf -- "$TMP_DIR"
    fi
}
trap cleanup EXIT
trap 'cleanup; trap - EXIT; exit 130' INT
trap 'cleanup; trap - EXIT; exit 143' TERM

# =============================================================================
# 1. PRUEBAS UNITARIAS (retención simulada + guardrails de seguridad)
# =============================================================================
echo "=== 1. Pruebas unitarias (retención y guardrails) ==="

# 1a. Plan de retención con fechas simuladas (ref: 2026-12-04):
# - 35 días diarios consecutivos: 2026-10-31 .. 2026-12-04 (los 30 más recientes son 2026-11-05 .. 2026-12-04)
# - Dos respaldos el mismo día 2026-12-04 (03:45 y 15:00): debe conservar 15:00 (último del día)
#   y también el 1.º del mes 2026-12-01 (03:45)
# - Mensuales 2025-10 a 2026-10 (día 01 y día 15 de cada mes):
#   * Últimos 12 meses respecto a 2026-12 son 2026-01 .. 2026-12
#   * 2026-01-01 .. 2026-10-01 se conservan (1.º del mes); 2026-01-15 .. 2026-10-15 se borran
#   * 2025-10-01, 2025-11-01, 2025-12-01 se borran (fuera de los últimos 12 meses)
#   * 2026-11-01 se conserva (1.º del mes 2026-11), 2026-11-02..04 se borran (fuera de últimos 30 días)
# - Archivo ajeno: notas.txt no aparece nunca en la lista de borrado
SIM_LIST="$TMP_DIR/sim-list.txt"
{
    # Meses antiguos (2025-10 a 2026-10, días 01 y 15)
    for ym in 202510 202511 202512 202601 202602 202603 202604 202605 202606 202607 202608 202609 202610; do
        printf 'facturas_monrachem_%s01T034500Z.sql.gz.age\n' "$ym"
        printf 'facturas_monrachem_%s15T034500Z.sql.gz.age\n' "$ym"
    done
    # Noviembre 2026 completo (días 01..30)
    for d in $(seq -w 1 30); do
        printf 'facturas_monrachem_202611%sT034500Z.sql.gz.age\n' "$d"
    done
    # Diciembre 2026 días 01..04 (dos el día 04)
    for d in 01 02 03; do
        printf 'facturas_monrachem_202612%sT034500Z.sql.gz.age\n' "$d"
    done
    printf 'facturas_monrachem_20261204T034500Z.sql.gz.age\n'
    printf 'facturas_monrachem_20261204T150000Z.sql.gz.age\n'
    # Archivo ajeno
    printf 'notas.txt\n'
    printf 'otra_base_20250101T000000Z.sql.gz.age\n'
} > "$SIM_LIST"

TO_DEL="$(bash "$BACKUP_SH" --plan-retention --database facturas_monrachem --now 20261204T150000Z < "$SIM_LIST")"

assert_not_contains "$TO_DEL" "facturas_monrachem_20261204T150000Z.sql.gz.age" "conserva el más reciente del día actual"
assert_contains     "$TO_DEL" "facturas_monrachem_20261204T034500Z.sql.gz.age" "elimina duplicado más antiguo del mismo día"
assert_not_contains "$TO_DEL" "facturas_monrachem_20261105T034500Z.sql.gz.age" "conserva el día 30 de la ventana diaria (2026-11-05)"
assert_contains     "$TO_DEL" "facturas_monrachem_20261104T034500Z.sql.gz.age" "elimina el día 31 fuera de ventana diaria (2026-11-04)"
assert_not_contains "$TO_DEL" "facturas_monrachem_20261101T034500Z.sql.gz.age" "conserva el primero del mes 2026-11 aunque salga de 30 días"
assert_not_contains "$TO_DEL" "facturas_monrachem_20260101T034500Z.sql.gz.age" "conserva el primero del mes 2026-01 (mes 12 hacia atrás)"
assert_contains     "$TO_DEL" "facturas_monrachem_20260115T034500Z.sql.gz.age" "elimina día 15 de 2026-01"
assert_contains     "$TO_DEL" "facturas_monrachem_20251201T034500Z.sql.gz.age" "elimina mes 13 hacia atrás (2025-12-01)"
assert_not_contains "$TO_DEL" "notas.txt" "ignora archivos ajenos al patrón"
assert_not_contains "$TO_DEL" "otra_base_20250101T000000Z.sql.gz.age" "ignora archivos de otra base"

# 1b. Guardrail de permisos 600 en s3.env
BAD_ENV="$TMP_DIR/bad-s3.env"
printf 'S3_ENDPOINT=http://127.0.0.1:9000\nS3_BUCKET=erp-backups\nS3_ACCESS_KEY_ID=k\nS3_SECRET_ACCESS_KEY=s\n' > "$BAD_ENV"
chmod 644 "$BAD_ENV"
if bash "$BACKUP_SH" --s3-env-file "$BAD_ENV" --age-recipient age1testdummy > /dev/null 2>&1; then
    fail "backup-s3.sh debió rechazar archivo s3.env con permisos 644"
else
    pass "backup-s3.sh rechaza archivo s3.env con permisos 644"
fi

# 1c. Guardrail de restore-s3.sh contra whats_orders_mysql sin --allow-production
GOOD_ENV="$TMP_DIR/good-s3.env"
cp "$BAD_ENV" "$GOOD_ENV"
chmod 600 "$GOOD_ENV"
DUMMY_KEY="$TMP_DIR/dummy.key"
printf 'AGE-SECRET-KEY-1DUMMY\n' > "$DUMMY_KEY"
chmod 600 "$DUMMY_KEY"
if bash "$RESTORE_SH" --s3-env-file "$GOOD_ENV" --age-identity "$DUMMY_KEY" --mysql-container whats_orders_mysql --latest > /dev/null 2>&1; then
    fail "restore-s3.sh debió negarse contra whats_orders_mysql sin --allow-production"
else
    pass "restore-s3.sh se niega a ejecutarse contra whats_orders_mysql sin --allow-production"
fi

if [ "$UNIT_ONLY" -eq 1 ]; then
    echo "Resumen (unitarias): $PASS OK, $FAIL FAIL"
    exit 0
fi

# =============================================================================
# 2. PRUEBAS E2E CON CONTENEDORES DESECHABLES (MySQL 8.0.32 + MinIO S3 + age)
# =============================================================================
echo "=== 2. Pruebas E2E (MySQL 8.0.32 + S3 local SigV4 + age real) ==="

for bin in docker rclone gzip sha256sum; do
    command -v "$bin" > /dev/null 2>&1 || fail "falta '$bin' para ejecutar pruebas E2E"
done

# Preparar age: usar el binario local si existe o un contenedor temporal alpine con age
AGE_WRAPPER=""
AGE_KEYGEN_WRAPPER=""
if command -v age > /dev/null 2>&1 && command -v age-keygen > /dev/null 2>&1; then
    AGE_WRAPPER="$(command -v age)"
    AGE_KEYGEN_WRAPPER="$(command -v age-keygen)"
else
    echo "  (age no está en el host; levantando contenedor temporal t076-test-age sobre alpine:latest)"
    docker run -d --name t076-test-age -v /tmp:/tmp alpine:latest sh -c 'apk add --no-cache age >/dev/null && sleep 600' > /dev/null
    CONTAINERS_STARTED+=(t076-test-age)
    for _ in $(seq 1 40); do
        if docker exec t076-test-age sh -c 'command -v age >/dev/null 2>&1'; then
            break
        fi
        sleep 1
    done
    docker exec t076-test-age sh -c 'command -v age >/dev/null 2>&1' || fail "no se pudo instalar age en t076-test-age"
    AGE_WRAPPER="$TMP_DIR/age-wrapper.sh"
    cat > "$AGE_WRAPPER" <<EOF
#!/usr/bin/env bash
exec docker exec -u "$(id -u):$(id -g)" -i t076-test-age age "\$@"
EOF
    chmod +x "$AGE_WRAPPER"
    AGE_KEYGEN_WRAPPER="$TMP_DIR/age-keygen-wrapper.sh"
    cat > "$AGE_KEYGEN_WRAPPER" <<EOF
#!/usr/bin/env bash
exec docker exec -u "$(id -u):$(id -g)" -i t076-test-age age-keygen "\$@"
EOF
    chmod +x "$AGE_KEYGEN_WRAPPER"
fi

# Generar par de claves age efímero
AGE_KEY="$TMP_DIR/ephemeral.key"
AGE_PUB="$TMP_DIR/ephemeral.pub"
"$AGE_KEYGEN_WRAPPER" -o "$AGE_KEY" 2> /dev/null
chmod 600 "$AGE_KEY"
grep '^# public key:' "$AGE_KEY" | awk '{print $4}' > "$AGE_PUB"
pass "par de claves age efímero generado"

# Levantar servidor S3 local (rclone serve s3, SigV4, solo 127.0.0.1)
S3_PORT=19076
S3_USER="t076s3key"
S3_PASS="t076s3secret123"
S3_ROOT="$TMP_DIR/s3-store"
mkdir -p "$S3_ROOT/erp-backups"
RCLONE_CONFIG=/dev/null rclone serve s3 "$S3_ROOT" \
    --addr "127.0.0.1:${S3_PORT}" \
    --auth-key "${S3_USER},${S3_PASS}" \
    --force-path-style \
    > "$TMP_DIR/s3-server.log" 2>&1 &
S3_SERVER_PID="$!"

# Crear archivo S3 env (600) con el mismo proveedor `Other` que pve2_garage
S3_ENV="$TMP_DIR/s3.env"
cat > "$S3_ENV" <<EOF
S3_ENDPOINT=http://127.0.0.1:${S3_PORT}
S3_BUCKET=erp-backups
S3_REGION=us-east-1
S3_PREFIX=erp/mysql
S3_PROVIDER=Other
S3_FORCE_PATH_STYLE=true
S3_ACCESS_KEY_ID=${S3_USER}
S3_SECRET_ACCESS_KEY=${S3_PASS}
AGE_RECIPIENT_FILE=${AGE_PUB}
EOF
chmod 600 "$S3_ENV"

rclone_s3() {
    RCLONE_CONFIG=/dev/null \
    RCLONE_CONFIG_ERPBK_TYPE=s3 \
    RCLONE_CONFIG_ERPBK_PROVIDER=Other \
    RCLONE_CONFIG_ERPBK_ACCESS_KEY_ID="$S3_USER" \
    RCLONE_CONFIG_ERPBK_SECRET_ACCESS_KEY="$S3_PASS" \
    RCLONE_CONFIG_ERPBK_ENDPOINT="http://127.0.0.1:${S3_PORT}" \
    RCLONE_CONFIG_ERPBK_REGION=us-east-1 \
    RCLONE_CONFIG_ERPBK_FORCE_PATH_STYLE=true \
    RCLONE_CONFIG_ERPBK_NO_CHECK_BUCKET=true \
    rclone "$@"
}

for _ in $(seq 1 20); do
    if rclone_s3 lsd erpbk: > /dev/null 2>&1; then
        break
    fi
    sleep 0.5
done
rclone_s3 lsd erpbk: > /dev/null 2>&1 || fail "servidor S3 local no respondió a tiempo"
pass "servidor S3 local (SigV4) iniciado y bucket erp-backups disponible"

# Levantar MySQL origen y destino (mysql:8.0.32, tmpfs, zona Costa Rica)
for cname in t076-test-mysql-src t076-test-mysql-dst; do
    docker run -d --name "$cname" --tmpfs /var/lib/mysql \
        -e MYSQL_ROOT_PASSWORD=t076rootpass \
        -e MYSQL_DATABASE=facturas_test \
        -e TZ=America/Costa_Rica \
        mysql:8.0.32 --default-time-zone=-06:00 > /dev/null
    CONTAINERS_STARTED+=("$cname")
done

for cname in t076-test-mysql-src t076-test-mysql-dst; do
    for _ in $(seq 1 40); do
        if docker exec "$cname" mysqladmin ping -h 127.0.0.1 -u root -pt076rootpass --silent > /dev/null 2>&1; then
            break
        fi
        sleep 1
    done
    docker exec "$cname" mysqladmin ping -h 127.0.0.1 -u root -pt076rootpass --silent > /dev/null 2>&1 || fail "$cname no respondió"
done

# Poblar origen con tabla, datos, procedimiento almacenado y trigger
docker exec -i t076-test-mysql-src mysql -u root -pt076rootpass facturas_test <<'SQL'
CREATE TABLE articulos_test (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    precio DECIMAL(10,2) NOT NULL
);
CREATE TABLE audit_test (
    id INT AUTO_INCREMENT PRIMARY KEY,
    articulo_id INT NOT NULL,
    creado_en DATETIME NOT NULL
);
DELIMITER ;;
CREATE PROCEDURE sp_contar_articulos()
BEGIN
    SELECT COUNT(*) AS total FROM articulos_test;
END ;;
CREATE TRIGGER trg_audit_articulo AFTER INSERT ON articulos_test
FOR EACH ROW
BEGIN
    INSERT INTO audit_test (articulo_id, creado_en) VALUES (NEW.id, NOW());
END ;;
DELIMITER ;
INSERT INTO articulos_test (nombre, precio) VALUES ('Cloro 3%', 1130.00), ('Jabon', 2260.00);
SQL
pass "MySQL origen poblado con datos, procedimiento almacenado y trigger"

# Sembrar objetos históricos simulados en S3 local para probar retención real en S3
SEED_DIR="$TMP_DIR/seed-s3"
mkdir -p "$SEED_DIR"
for name in \
    facturas_test_20251101T034500Z.sql.gz.age \
    facturas_test_20260101T034500Z.sql.gz.age \
    facturas_test_20260115T034500Z.sql.gz.age \
    facturas_test_20261101T034500Z.sql.gz.age \
    facturas_test_20261103T034500Z.sql.gz.age \
    facturas_test_20261104T034500Z.sql.gz.age \
    keep-unrelated.txt; do
    printf 'dummy-%s\n' "$name" > "$SEED_DIR/$name"
done
for d in $(seq -w 5 30); do
    printf 'daily-%s\n' "$d" > "$SEED_DIR/facturas_test_202611${d}T034500Z.sql.gz.age"
done
for d in 01 02 03; do
    printf 'daily-dec-%s\n' "$d" > "$SEED_DIR/facturas_test_202612${d}T034500Z.sql.gz.age"
done
rclone_s3 copy "$SEED_DIR" erpbk:erp-backups/erp/mysql > /dev/null
pass "objetos históricos simulados cargados en S3 local"

# Ejecutar backup-s3.sh (respaldo real + cifrado age + subida + verificación + retención)
STATE_FILE="$TMP_DIR/last-backup.status"
AGE_BIN="$AGE_WRAPPER" bash "$BACKUP_SH" \
    --s3-env-file "$S3_ENV" \
    --container t076-test-mysql-src \
    --database facturas_test \
    --state-file "$STATE_FILE" \
    --now 20261204T034500Z

assert_eq "$(grep '^STATUS=' "$STATE_FILE")" "STATUS=OK" "archivo de estado registra STATUS=OK"
assert_eq "$(grep '^BACKUP_STAMP_UTC=' "$STATE_FILE")" "BACKUP_STAMP_UTC=20261204T034500Z" "archivo de estado registra marca UTC del respaldo"

REMOTE_FILES="$(rclone_s3 lsf --files-only erpbk:erp-backups/erp/mysql)"
assert_contains     "$REMOTE_FILES" "facturas_test_20261204T034500Z.sql.gz.age" "respaldo real del día existe en S3"
assert_contains     "$REMOTE_FILES" "facturas_test_20261105T034500Z.sql.gz.age" "retención S3 conserva día 30 (2026-11-05)"
assert_not_contains "$REMOTE_FILES" "facturas_test_20261104T034500Z.sql.gz.age" "retención S3 borra día 31 (2026-11-04)"
assert_contains     "$REMOTE_FILES" "facturas_test_20261101T034500Z.sql.gz.age" "retención S3 conserva primero de mes 2026-11"
assert_contains     "$REMOTE_FILES" "facturas_test_20260101T034500Z.sql.gz.age" "retención S3 conserva primero de mes 2026-01"
assert_not_contains "$REMOTE_FILES" "facturas_test_20260115T034500Z.sql.gz.age" "retención S3 borra día 15 de 2026-01"
assert_not_contains "$REMOTE_FILES" "facturas_test_20251101T034500Z.sql.gz.age" "retención S3 borra mes fuera de 12 meses (2025-11)"
assert_contains     "$REMOTE_FILES" "keep-unrelated.txt" "retención S3 respeta archivos ajenos"

# Verificar que el objeto en S3 realmente está cifrado (no es gzip en claro)
rclone_s3 copyto erpbk:erp-backups/erp/mysql/facturas_test_20261204T034500Z.sql.gz.age "$TMP_DIR/check-enc.bin"
if gzip -t "$TMP_DIR/check-enc.bin" 2> /dev/null; then
    fail "el objeto subido parece gzip sin cifrar"
else
    pass "el objeto en S3 está cifrado con age (no legible como gzip en claro)"
fi

# Verificar que si el respaldo falla, termina != 0, NO borra respaldos previos y NO pisa el archivo de estado
COUNT_BEFORE="$(printf '%s\n' "$REMOTE_FILES" | wc -l)"
STATE_BEFORE="$(cat "$STATE_FILE")"
if AGE_BIN="$AGE_WRAPPER" bash "$BACKUP_SH" \
    --s3-env-file "$S3_ENV" \
    --container t076-contenedor-inexistente \
    --database facturas_test \
    --state-file "$STATE_FILE" \
    --now 20261205T034500Z > /dev/null 2>&1; then
    fail "backup-s3.sh debió fallar con contenedor inexistente"
else
    pass "backup-s3.sh falla con código distinto de cero ante error de mysqldump"
fi
COUNT_AFTER="$(rclone_s3 lsf --files-only erpbk:erp-backups/erp/mysql | wc -l)"
assert_eq "$COUNT_AFTER" "$COUNT_BEFORE" "respaldo fallido no borra respaldos anteriores en S3"
assert_eq "$(cat "$STATE_FILE")" "$STATE_BEFORE" "respaldo fallido no sobrescribe el archivo de estado"

# Restaurar en t076-test-mysql-dst con restore-s3.sh --latest
AGE_BIN="$AGE_WRAPPER" bash "$RESTORE_SH" \
    --s3-env-file "$S3_ENV" \
    --age-identity "$AGE_KEY" \
    --mysql-container t076-test-mysql-dst \
    --database facturas_test \
    --latest

RESTORED_ROWS="$(docker exec t076-test-mysql-dst mysql -u root -pt076rootpass -N facturas_test -e "SELECT COUNT(*) FROM articulos_test;")"
assert_eq "$RESTORED_ROWS" "2" "restauración recuperó los 2 registros de articulos_test"

SP_RES="$(docker exec t076-test-mysql-dst mysql -u root -pt076rootpass -N facturas_test -e "CALL sp_contar_articulos();")"
assert_eq "$SP_RES" "2" "restauración recuperó y ejecutó el procedimiento almacenado sp_contar_articulos()"

docker exec t076-test-mysql-dst mysql -u root -pt076rootpass facturas_test -e "INSERT INTO articulos_test (nombre, precio) VALUES ('Desinfectante', 3390.00);"
AUDIT_ROWS="$(docker exec t076-test-mysql-dst mysql -u root -pt076rootpass -N facturas_test -e "SELECT COUNT(*) FROM audit_test;")"
assert_eq "$AUDIT_ROWS" "3" "restauración recuperó el trigger trg_audit_articulo (2 históricos + 1 nuevo)"

echo "=== Resumen: $PASS pruebas pasadas, $FAIL fallidas ==="
