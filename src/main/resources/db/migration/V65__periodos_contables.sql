-- ============================================================================
-- V65: períodos contables mensuales, foto de cierre, historial y trazabilidad
-- de corrimiento (T-064, ADR-079, P-018, P-068)
-- ============================================================================
-- 1. Tablas:
--    - periodos_contables: un mes sin fila es ABIERTO; la fila se crea al cerrar.
--    - periodos_contables_foto: totales por cuenta del mes + fila resumen del balance
--      de comprobación al cerrar (es_total_general = TRUE).
--    - periodos_contables_historial: bitácora inmutable de CIERRE y REAPERTURA.
-- 2. Columnas en asientos_contables: fecha_original y motivo_corrimiento para
--    trazabilidad cuando una nota de crédito, factura sustituta o CxP/compra se
--    corre al primer día del primer período abierto (ADR-079 §3b, ADR-050 §1).
-- 3. Permisos críticos: CONTABILIDAD_PERIODO_CERRAR y CONTABILIDAD_PERIODO_REABRIR,
--    asignados al rol ADMIN.
-- 4. Carga inicial ADR-079 §7: cierra setiembre (2026-09) y octubre (2026-10) solo
--    si cumplen las prevalidaciones (sin borradores, sin notas EN_TRAMITE y balance
--    cuadrado), registrando foto e historial con usuario sistema y motivo
--    «Carga inicial ADR-079».
-- ============================================================================

CREATE TABLE IF NOT EXISTS periodos_contables (
    id                       BIGINT        NOT NULL AUTO_INCREMENT,
    anio                     INT           NOT NULL,
    mes                      INT           NOT NULL,
    estado                   VARCHAR(12)   NOT NULL,
    cerrado_por              INT           NULL,
    fecha_cierre             DATETIME      NULL,
    reabierto_por            INT           NULL,
    fecha_reapertura         DATETIME      NULL,
    motivo_reapertura        VARCHAR(300)  NULL,
    total_debe_cierre        DECIMAL(15,2) NULL,
    total_haber_cierre       DECIMAL(15,2) NULL,
    cantidad_asientos_cierre INT           NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_periodo_contable_anio_mes UNIQUE (anio, mes),
    CONSTRAINT ck_periodo_contable_mes CHECK (mes BETWEEN 1 AND 12),
    CONSTRAINT ck_periodo_contable_estado CHECK (estado IN ('ABIERTO', 'CERRADO'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS periodos_contables_foto (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    periodo_id       BIGINT        NOT NULL,
    cuenta_id        BIGINT        NULL,
    cuenta_codigo    VARCHAR(50)   NULL,
    cuenta_nombre    VARCHAR(200)  NULL,
    es_total_general BOOLEAN       NOT NULL DEFAULT FALSE,
    total_debe       DECIMAL(15,2) NOT NULL,
    total_haber      DECIMAL(15,2) NOT NULL,
    saldo            DECIMAL(15,2) NOT NULL,
    saldo_deudor     DECIMAL(15,2) NOT NULL,
    saldo_acreedor   DECIMAL(15,2) NOT NULL,
    fecha_foto       DATETIME      NOT NULL,
    PRIMARY KEY (id),
    KEY idx_pcf_periodo (periodo_id),
    CONSTRAINT fk_pcf_periodo FOREIGN KEY (periodo_id) REFERENCES periodos_contables (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS periodos_contables_historial (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    periodo_id        BIGINT        NOT NULL,
    accion            VARCHAR(12)   NOT NULL,
    usuario_id        INT           NULL,
    usuario_nombre    VARCHAR(120)  NOT NULL,
    fecha_hora        DATETIME      NOT NULL,
    motivo            VARCHAR(300)  NOT NULL,
    total_debe        DECIMAL(15,2) NULL,
    total_haber       DECIMAL(15,2) NULL,
    cantidad_asientos INT           NULL,
    PRIMARY KEY (id),
    KEY idx_pch_periodo (periodo_id),
    CONSTRAINT fk_pch_periodo FOREIGN KEY (periodo_id) REFERENCES periodos_contables (id),
    CONSTRAINT ck_pch_accion CHECK (accion IN ('CIERRE', 'REAPERTURA'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Columnas de trazabilidad de corrimiento en asientos_contables (idempotente)
SET @t064_falta_fecha_orig := (
    SELECT COUNT(*) = 0 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'asientos_contables' AND column_name = 'fecha_original'
);
SET @t064_sql := IF(@t064_falta_fecha_orig,
    'ALTER TABLE asientos_contables ADD COLUMN fecha_original DATE NULL', 'DO 0');
PREPARE t064_stmt FROM @t064_sql;
EXECUTE t064_stmt;
DEALLOCATE PREPARE t064_stmt;

SET @t064_falta_motivo_corr := (
    SELECT COUNT(*) = 0 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'asientos_contables' AND column_name = 'motivo_corrimiento'
);
SET @t064_sql := IF(@t064_falta_motivo_corr,
    'ALTER TABLE asientos_contables ADD COLUMN motivo_corrimiento VARCHAR(300) NULL', 'DO 0');
PREPARE t064_stmt FROM @t064_sql;
EXECUTE t064_stmt;
DEALLOCATE PREPARE t064_stmt;

-- Permisos críticos para cierre y reapertura de períodos contables (ADR-079 §6)
INSERT IGNORE INTO permiso
    (codigo, nombre, descripcion, categoria, es_critico, activo, create_by, create_date, update_by, update_date)
VALUES
    ('CONTABILIDAD_PERIODO_CERRAR', 'Cerrar períodos contables',
     'Prevalidar y cerrar períodos contables mensuales (operación crítica)',
     'Contabilidad', true, true, NULL, NOW(), NULL, NULL),
    ('CONTABILIDAD_PERIODO_REABRIR', 'Reabrir períodos contables',
     'Reabrir el último período contable cerrado con motivo obligatorio (operación crítica)',
     'Contabilidad', true, true, NULL, NOW(), NULL, NULL);

INSERT IGNORE INTO rol_permiso (id_rol, id_permiso)
    SELECT r.id_rol, p.id_permiso
    FROM rol r
    JOIN permiso p ON p.codigo IN ('CONTABILIDAD_PERIODO_CERRAR', 'CONTABILIDAD_PERIODO_REABRIR')
    WHERE r.codigo = 'ADMIN';

-- ============================================================================
-- Carga inicial ADR-079 §7: setiembre 2026 (2026-09) y octubre 2026 (2026-10)
-- Solo cierra cada mes si no existe ya y cumple las prevalidaciones:
--   * 0 asientos BORRADOR en el mes
--   * 0 notas_factura EN_TRAMITE con fecha_contable en el mes
--   * Balance de comprobación cuadrado (SUM(debe) = SUM(haber) en CONTABILIZADO)
--   * Sin mes anterior con asientos abierto (setiembre va antes de octubre)
-- ============================================================================

-- Setiembre 2026 (solo en bases con operación histórica previa a noviembre 2026; bases vacías de pruebas quedan abiertas)
SET @t064_sep_ok := (
    SELECT
        EXISTS (SELECT 1 FROM factura WHERE create_date < '2026-11-01')
        AND NOT EXISTS (SELECT 1 FROM periodos_contables WHERE anio = 2026 AND mes = 9)
        AND NOT EXISTS (SELECT 1 FROM asientos_contables WHERE estado = 'BORRADOR' AND fecha BETWEEN '2026-09-01' AND '2026-09-30')
        AND NOT EXISTS (SELECT 1 FROM nota_factura WHERE estado = 'EN_TRAMITE' AND fecha_contable BETWEEN '2026-09-01' AND '2026-09-30')
        AND NOT EXISTS (SELECT 1 FROM asientos_contables WHERE fecha < '2026-09-01')
        AND (
            SELECT COALESCE(SUM(d.debe), 0) = COALESCE(SUM(d.haber), 0)
            FROM detalles_asiento d
            JOIN asientos_contables a ON a.id = d.asiento_id
            WHERE a.estado = 'CONTABILIZADO' AND a.fecha BETWEEN '2026-09-01' AND '2026-09-30'
        )
);

INSERT INTO periodos_contables (anio, mes, estado, cerrado_por, fecha_cierre, total_debe_cierre, total_haber_cierre, cantidad_asientos_cierre)
SELECT
    2026, 9, 'CERRADO', NULL, NOW(),
    COALESCE((SELECT SUM(d.debe) FROM detalles_asiento d JOIN asientos_contables a ON a.id = d.asiento_id WHERE a.estado = 'CONTABILIZADO' AND a.fecha BETWEEN '2026-09-01' AND '2026-09-30'), 0.00),
    COALESCE((SELECT SUM(d.haber) FROM detalles_asiento d JOIN asientos_contables a ON a.id = d.asiento_id WHERE a.estado = 'CONTABILIZADO' AND a.fecha BETWEEN '2026-09-01' AND '2026-09-30'), 0.00),
    (SELECT COUNT(*) FROM asientos_contables WHERE estado = 'CONTABILIZADO' AND fecha BETWEEN '2026-09-01' AND '2026-09-30')
FROM DUAL
WHERE @t064_sep_ok = 1;

SET @t064_sep_id := (SELECT id FROM periodos_contables WHERE anio = 2026 AND mes = 9 AND @t064_sep_ok = 1);

INSERT INTO periodos_contables_foto
    (periodo_id, cuenta_id, cuenta_codigo, cuenta_nombre, es_total_general, total_debe, total_haber, saldo, saldo_deudor, saldo_acreedor, fecha_foto)
SELECT
    @t064_sep_id, c.id, c.codigo, c.nombre, FALSE,
    COALESCE(SUM(d.debe), 0.00),
    COALESCE(SUM(d.haber), 0.00),
    COALESCE(SUM(d.debe), 0.00) - COALESCE(SUM(d.haber), 0.00),
    GREATEST(COALESCE(SUM(d.debe), 0.00) - COALESCE(SUM(d.haber), 0.00), 0.00),
    GREATEST(COALESCE(SUM(d.haber), 0.00) - COALESCE(SUM(d.debe), 0.00), 0.00),
    NOW()
FROM detalles_asiento d
JOIN asientos_contables a ON a.id = d.asiento_id
JOIN cuentas_contables c ON c.id = d.cuenta_id
WHERE @t064_sep_id IS NOT NULL AND a.estado = 'CONTABILIZADO' AND a.fecha BETWEEN '2026-09-01' AND '2026-09-30'
GROUP BY c.id, c.codigo, c.nombre;

INSERT INTO periodos_contables_foto
    (periodo_id, cuenta_id, cuenta_codigo, cuenta_nombre, es_total_general, total_debe, total_haber, saldo, saldo_deudor, saldo_acreedor, fecha_foto)
SELECT
    p.id, NULL, NULL, 'TOTAL BALANCE DE COMPROBACIÓN', TRUE,
    COALESCE(p.total_debe_cierre, 0.00),
    COALESCE(p.total_haber_cierre, 0.00),
    COALESCE(p.total_debe_cierre, 0.00) - COALESCE(p.total_haber_cierre, 0.00),
    COALESCE((SELECT SUM(f.saldo_deudor) FROM periodos_contables_foto f WHERE f.periodo_id = p.id AND f.es_total_general = FALSE), 0.00),
    COALESCE((SELECT SUM(f.saldo_acreedor) FROM periodos_contables_foto f WHERE f.periodo_id = p.id AND f.es_total_general = FALSE), 0.00),
    NOW()
FROM periodos_contables p
WHERE p.id = @t064_sep_id;

INSERT INTO periodos_contables_historial
    (periodo_id, accion, usuario_id, usuario_nombre, fecha_hora, motivo, total_debe, total_haber, cantidad_asientos)
SELECT
    p.id, 'CIERRE', NULL, 'sistema', NOW(), 'Carga inicial ADR-079',
    p.total_debe_cierre, p.total_haber_cierre, p.cantidad_asientos_cierre
FROM periodos_contables p
WHERE p.id = @t064_sep_id;

-- Octubre 2026 (solo en bases con operación histórica previa a noviembre 2026)
SET @t064_oct_ok := (
    SELECT
        EXISTS (SELECT 1 FROM factura WHERE create_date < '2026-11-01')
        AND NOT EXISTS (SELECT 1 FROM periodos_contables WHERE anio = 2026 AND mes = 10)
        AND NOT EXISTS (SELECT 1 FROM asientos_contables WHERE estado = 'BORRADOR' AND fecha BETWEEN '2026-10-01' AND '2026-10-31')
        AND NOT EXISTS (SELECT 1 FROM nota_factura WHERE estado = 'EN_TRAMITE' AND fecha_contable BETWEEN '2026-10-01' AND '2026-10-31')
        AND (
            NOT EXISTS (SELECT 1 FROM asientos_contables WHERE fecha < '2026-10-01')
            OR EXISTS (SELECT 1 FROM periodos_contables WHERE anio = 2026 AND mes = 9 AND estado = 'CERRADO')
        )
        AND (
            SELECT COALESCE(SUM(d.debe), 0) = COALESCE(SUM(d.haber), 0)
            FROM detalles_asiento d
            JOIN asientos_contables a ON a.id = d.asiento_id
            WHERE a.estado = 'CONTABILIZADO' AND a.fecha BETWEEN '2026-10-01' AND '2026-10-31'
        )
);

INSERT INTO periodos_contables (anio, mes, estado, cerrado_por, fecha_cierre, total_debe_cierre, total_haber_cierre, cantidad_asientos_cierre)
SELECT
    2026, 10, 'CERRADO', NULL, NOW(),
    COALESCE((SELECT SUM(d.debe) FROM detalles_asiento d JOIN asientos_contables a ON a.id = d.asiento_id WHERE a.estado = 'CONTABILIZADO' AND a.fecha BETWEEN '2026-10-01' AND '2026-10-31'), 0.00),
    COALESCE((SELECT SUM(d.haber) FROM detalles_asiento d JOIN asientos_contables a ON a.id = d.asiento_id WHERE a.estado = 'CONTABILIZADO' AND a.fecha BETWEEN '2026-10-01' AND '2026-10-31'), 0.00),
    (SELECT COUNT(*) FROM asientos_contables WHERE estado = 'CONTABILIZADO' AND fecha BETWEEN '2026-10-01' AND '2026-10-31')
FROM DUAL
WHERE @t064_oct_ok = 1;

SET @t064_oct_id := (SELECT id FROM periodos_contables WHERE anio = 2026 AND mes = 10 AND @t064_oct_ok = 1);

INSERT INTO periodos_contables_foto
    (periodo_id, cuenta_id, cuenta_codigo, cuenta_nombre, es_total_general, total_debe, total_haber, saldo, saldo_deudor, saldo_acreedor, fecha_foto)
SELECT
    @t064_oct_id, c.id, c.codigo, c.nombre, FALSE,
    COALESCE(SUM(d.debe), 0.00),
    COALESCE(SUM(d.haber), 0.00),
    COALESCE(SUM(d.debe), 0.00) - COALESCE(SUM(d.haber), 0.00),
    GREATEST(COALESCE(SUM(d.debe), 0.00) - COALESCE(SUM(d.haber), 0.00), 0.00),
    GREATEST(COALESCE(SUM(d.haber), 0.00) - COALESCE(SUM(d.debe), 0.00), 0.00),
    NOW()
FROM detalles_asiento d
JOIN asientos_contables a ON a.id = d.asiento_id
JOIN cuentas_contables c ON c.id = d.cuenta_id
WHERE @t064_oct_id IS NOT NULL AND a.estado = 'CONTABILIZADO' AND a.fecha BETWEEN '2026-10-01' AND '2026-10-31'
GROUP BY c.id, c.codigo, c.nombre;

INSERT INTO periodos_contables_foto
    (periodo_id, cuenta_id, cuenta_codigo, cuenta_nombre, es_total_general, total_debe, total_haber, saldo, saldo_deudor, saldo_acreedor, fecha_foto)
SELECT
    p.id, NULL, NULL, 'TOTAL BALANCE DE COMPROBACIÓN', TRUE,
    COALESCE(p.total_debe_cierre, 0.00),
    COALESCE(p.total_haber_cierre, 0.00),
    COALESCE(p.total_debe_cierre, 0.00) - COALESCE(p.total_haber_cierre, 0.00),
    COALESCE((SELECT SUM(f.saldo_deudor) FROM periodos_contables_foto f WHERE f.periodo_id = p.id AND f.es_total_general = FALSE), 0.00),
    COALESCE((SELECT SUM(f.saldo_acreedor) FROM periodos_contables_foto f WHERE f.periodo_id = p.id AND f.es_total_general = FALSE), 0.00),
    NOW()
FROM periodos_contables p
WHERE p.id = @t064_oct_id;

INSERT INTO periodos_contables_historial
    (periodo_id, accion, usuario_id, usuario_nombre, fecha_hora, motivo, total_debe, total_haber, cantidad_asientos)
SELECT
    p.id, 'CIERRE', NULL, 'sistema', NOW(), 'Carga inicial ADR-079',
    p.total_debe_cierre, p.total_haber_cierre, p.cantidad_asientos_cierre
FROM periodos_contables p
WHERE p.id = @t064_oct_id;
