-- ============================================================================
-- V67: cierre anual con cuenta intermedia 3.3.01, parámetros de cierre,
-- tabla cierres_anuales y FK asientos_contables.cierre_anual_id
-- (T-069, ADR-080 §2–4, ADR-083)
-- ============================================================================

-- 1. Cuenta agrupadora 3.3 «Resultados del ejercicio» (padre 3, CAPITAL, ACREEDORA, grupo)
SET @v67_padre_3 := (SELECT id FROM cuentas_contables WHERE codigo = '3' LIMIT 1);
SET @v67_existe_33 := (SELECT COUNT(*) FROM cuentas_contables WHERE codigo = '3.3');

INSERT INTO cuentas_contables
    (acepta_movimientos, activa, codigo, descripcion, naturaleza, nivel, nombre, tipo, cuenta_padre_id)
SELECT
    0, 1, '3.3', 'Resultados del ejercicio (ADR-080)', 'ACREEDORA', 2,
    'Resultados del ejercicio', 'CAPITAL', @v67_padre_3
FROM DUAL
WHERE @v67_padre_3 IS NOT NULL AND @v67_existe_33 = 0;

-- 2. Cuenta hoja 3.3.01 «Utilidad (pérdida) del ejercicio» (padre 3.3, CAPITAL, ACREEDORA, acepta movimientos)
SET @v67_padre_33 := (SELECT id FROM cuentas_contables WHERE codigo = '3.3' LIMIT 1);
SET @v67_existe_3301 := (SELECT COUNT(*) FROM cuentas_contables WHERE codigo = '3.3.01');

INSERT INTO cuentas_contables
    (acepta_movimientos, activa, codigo, descripcion, naturaleza, nivel, nombre, tipo, cuenta_padre_id)
SELECT
    1, 1, '3.3.01', 'Cuenta intermedia del cierre anual (ADR-080)', 'ACREEDORA', 3,
    'Utilidad (pérdida) del ejercicio', 'CAPITAL', @v67_padre_33
FROM DUAL
WHERE @v67_padre_33 IS NOT NULL AND @v67_existe_3301 = 0;

-- 3. Parámetros contables del cierre anual (idempotente)
SET @v67_id_3301 := (SELECT id FROM cuentas_contables WHERE codigo = '3.3.01' LIMIT 1);
SET @v67_id_3201 := (SELECT id FROM cuentas_contables WHERE codigo = '3.2.01' LIMIT 1);

INSERT INTO parametros_contables (clave, descripcion, cuenta_contable_id)
SELECT 'CIERRE_RESULTADO_EJERCICIO',
       'Cuenta intermedia de utilidad o pérdida del ejercicio al cierre anual (ADR-080)',
       @v67_id_3301
FROM DUAL
WHERE @v67_id_3301 IS NOT NULL
ON DUPLICATE KEY UPDATE
    cuenta_contable_id = VALUES(cuenta_contable_id),
    descripcion = VALUES(descripcion);

INSERT INTO parametros_contables (clave, descripcion, cuenta_contable_id)
SELECT 'CIERRE_UTILIDADES_RETENIDAS',
       'Cuenta de utilidades retenidas destino del traslado al 01-01 del año siguiente (ADR-080)',
       @v67_id_3201
FROM DUAL
WHERE @v67_id_3201 IS NOT NULL
ON DUPLICATE KEY UPDATE
    cuenta_contable_id = VALUES(cuenta_contable_id),
    descripcion = VALUES(descripcion);

-- 4. Tabla cierres_anuales (un único cierre VIGENTE por año mediante columna generada)
CREATE TABLE IF NOT EXISTS cierres_anuales (
    id                            BIGINT        NOT NULL AUTO_INCREMENT,
    anio                          INT           NOT NULL,
    estado                        VARCHAR(12)   NOT NULL,
    anio_vigente                  INT           GENERATED ALWAYS AS (CASE WHEN estado = 'VIGENTE' THEN anio ELSE NULL END) STORED,
    asiento_cierre_id             BIGINT        NULL,
    asiento_traslado_id           BIGINT        NULL,
    asiento_reversion_cierre_id   BIGINT        NULL,
    asiento_reversion_traslado_id BIGINT        NULL,
    resultado_neto                DECIMAL(15,2) NOT NULL,
    cerrado_por                   INT           NULL,
    cerrado_por_nombre            VARCHAR(120)  NOT NULL,
    fecha_cierre                  DATETIME      NOT NULL,
    revertido_por                 INT           NULL,
    revertido_por_nombre          VARCHAR(120)  NULL,
    fecha_reversion               DATETIME      NULL,
    motivo_reversion              VARCHAR(300)  NULL,
    PRIMARY KEY (id),
    KEY idx_ca_anio (anio),
    CONSTRAINT uk_cierre_anual_vigente UNIQUE (anio_vigente),
    CONSTRAINT ck_ca_estado CHECK (estado IN ('VIGENTE', 'REVERTIDO')),
    CONSTRAINT fk_ca_asiento_cierre FOREIGN KEY (asiento_cierre_id) REFERENCES asientos_contables (id),
    CONSTRAINT fk_ca_asiento_traslado FOREIGN KEY (asiento_traslado_id) REFERENCES asientos_contables (id),
    CONSTRAINT fk_ca_asiento_rev_cierre FOREIGN KEY (asiento_reversion_cierre_id) REFERENCES asientos_contables (id),
    CONSTRAINT fk_ca_asiento_rev_traslado FOREIGN KEY (asiento_reversion_traslado_id) REFERENCES asientos_contables (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 5. Columna asientos_contables.cierre_anual_id (FK nullable, idempotente; ADR-083 §1)
SET @v67_falta_col := (
    SELECT COUNT(*) = 0 FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'asientos_contables' AND column_name = 'cierre_anual_id'
);
SET @v67_sql := IF(@v67_falta_col,
    'ALTER TABLE asientos_contables ADD COLUMN cierre_anual_id BIGINT NULL', 'DO 0');
PREPARE v67_stmt FROM @v67_sql;
EXECUTE v67_stmt;
DEALLOCATE PREPARE v67_stmt;

SET @v67_falta_idx := (
    SELECT COUNT(*) = 0 FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'asientos_contables' AND index_name = 'idx_asiento_cierre_anual'
);
SET @v67_sql := IF(@v67_falta_idx,
    'CREATE INDEX idx_asiento_cierre_anual ON asientos_contables (cierre_anual_id)', 'DO 0');
PREPARE v67_stmt FROM @v67_sql;
EXECUTE v67_stmt;
DEALLOCATE PREPARE v67_stmt;

SET @v67_falta_fk := (
    SELECT COUNT(*) = 0 FROM information_schema.table_constraints
    WHERE table_schema = DATABASE() AND table_name = 'asientos_contables'
      AND constraint_name = 'fk_asiento_cierre_anual' AND constraint_type = 'FOREIGN KEY'
);
SET @v67_sql := IF(@v67_falta_fk,
    'ALTER TABLE asientos_contables ADD CONSTRAINT fk_asiento_cierre_anual FOREIGN KEY (cierre_anual_id) REFERENCES cierres_anuales (id)', 'DO 0');
PREPARE v67_stmt FROM @v67_sql;
EXECUTE v67_stmt;
DEALLOCATE PREPARE v67_stmt;
