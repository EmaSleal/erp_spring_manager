-- T-072 (ADR-087, docs/diseno/DECLARACION_D105.md): declaración D-105 del régimen simplificado.
-- V70 (Java) ya creó las cuentas y las claves de parametros_contables; esta migración agrega solo lo aditivo:
-- 1. parametro_rts.redondeo (COLONES | CENTIMOS): nulo en los tramos existentes; el cálculo falla con error explícito si falta.
-- 2. Tipo de asiento AUTOMATICO_IMPUESTO (ENUM como en V47/V50: se conservan los doce valores y su orden).
-- 3. declaracion_rts, declaracion_rts_categoria y declaracion_rts_linea. Una sola ORIGINAL no ANULADA por año y trimestre:
--    columna generada (nula para rectificativas y anuladas) con índice único.
-- 4. Permiso D105_DECLARAR (ADMIN).

ALTER TABLE parametro_rts ADD COLUMN redondeo VARCHAR(10) NULL;
ALTER TABLE parametro_rts ADD CONSTRAINT ck_parametro_rts_redondeo CHECK (redondeo IS NULL OR redondeo IN ('COLONES', 'CENTIMOS'));

ALTER TABLE asientos_contables
    MODIFY COLUMN tipo ENUM('AJUSTE','APERTURA','AUTOMATICO_COMPRA','AUTOMATICO_GASTO','AUTOMATICO_NOMINA',
                            'AUTOMATICO_PAGO','AUTOMATICO_VENTA','CIERRE','INGRESO','MANUAL',
                            'AUTOMATICO_NOTA_CREDITO','AUTOMATICO_DEVOLUCION_SALDO_FAVOR',
                            'AUTOMATICO_IMPUESTO') NOT NULL;

CREATE TABLE declaracion_rts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    anio INT NOT NULL,
    trimestre INT NOT NULL,
    tipo VARCHAR(15) NOT NULL,
    declaracion_original_id BIGINT NULL,
    estado VARCHAR(12) NOT NULL,
    parametro_rts_id BIGINT NOT NULL,
    redondeo VARCHAR(10) NOT NULL,
    total_computable DECIMAL(18,2) NOT NULL,
    cuota_iva DECIMAL(18,2) NOT NULL,
    renta DECIMAL(18,2) NOT NULL,
    cuota_total DECIMAL(18,2) NOT NULL,
    diferencia_iva DECIMAL(18,2) NULL,
    diferencia_renta DECIMAL(18,2) NULL,
    numero_tribu VARCHAR(50) NULL,
    fecha_presentacion DATE NULL,
    fecha_pago DATE NULL,
    cuenta_pago_id BIGINT NULL,
    asiento_cuota_id BIGINT NULL,
    asiento_pago_id BIGINT NULL,
    motivo_anulacion VARCHAR(300) NULL,
    fecha_calculo DATETIME NOT NULL,
    usuario_id INT NULL,
    fecha_modificacion DATETIME NULL,
    modificado_por INT NULL,
    original_activa_clave INT GENERATED ALWAYS AS
        (IF(tipo = 'ORIGINAL' AND estado <> 'ANULADA', anio * 10 + trimestre, NULL)) STORED,
    PRIMARY KEY (id),
    CONSTRAINT fk_declaracion_rts_original FOREIGN KEY (declaracion_original_id) REFERENCES declaracion_rts (id),
    CONSTRAINT fk_declaracion_rts_parametro FOREIGN KEY (parametro_rts_id) REFERENCES parametro_rts (id),
    CONSTRAINT fk_declaracion_rts_cuenta_pago FOREIGN KEY (cuenta_pago_id) REFERENCES cuentas_contables (id),
    CONSTRAINT fk_declaracion_rts_asiento_cuota FOREIGN KEY (asiento_cuota_id) REFERENCES asientos_contables (id),
    CONSTRAINT fk_declaracion_rts_asiento_pago FOREIGN KEY (asiento_pago_id) REFERENCES asientos_contables (id),
    CONSTRAINT uk_declaracion_rts_original_activa UNIQUE (original_activa_clave),
    CONSTRAINT ck_declaracion_rts_tipo CHECK (tipo IN ('ORIGINAL', 'RECTIFICATIVA')),
    CONSTRAINT ck_declaracion_rts_estado CHECK (estado IN ('CALCULADA', 'PRESENTADA', 'PAGADA', 'ANULADA')),
    CONSTRAINT ck_declaracion_rts_trimestre CHECK (trimestre BETWEEN 1 AND 4)
);
CREATE INDEX idx_declaracion_rts_periodo ON declaracion_rts (anio, trimestre);

CREATE TABLE declaracion_rts_categoria (
    id BIGINT NOT NULL AUTO_INCREMENT,
    declaracion_rts_id BIGINT NOT NULL,
    categoria VARCHAR(20) NOT NULL,
    lineas INT NOT NULL,
    base_crc DECIMAL(18,2) NOT NULL,
    iva_crc DECIMAL(18,2) NOT NULL,
    monto_computable DECIMAL(18,2) NOT NULL,
    factor DECIMAL(10,6) NOT NULL,
    cuota DECIMAL(28,8) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_declaracion_rts_categoria FOREIGN KEY (declaracion_rts_id) REFERENCES declaracion_rts (id) ON DELETE CASCADE,
    CONSTRAINT uk_declaracion_rts_categoria UNIQUE (declaracion_rts_id, categoria)
);

CREATE TABLE declaracion_rts_linea (
    id BIGINT NOT NULL AUTO_INCREMENT,
    declaracion_rts_id BIGINT NOT NULL,
    cxp_id BIGINT NOT NULL,
    cxp_linea_id BIGINT NOT NULL,
    categoria VARCHAR(20) NULL,
    monto_computable DECIMAL(18,2) NULL,
    incluida TINYINT(1) NOT NULL,
    motivo VARCHAR(200) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_declaracion_rts_linea FOREIGN KEY (declaracion_rts_id) REFERENCES declaracion_rts (id) ON DELETE CASCADE
);
CREATE INDEX idx_declaracion_rts_linea_decl ON declaracion_rts_linea (declaracion_rts_id);

INSERT IGNORE INTO permiso
    (codigo, nombre, descripcion, categoria, es_critico, activo, create_by, create_date, update_by, update_date)
VALUES
    ('D105_DECLARAR', 'Declarar el D-105',
     'Calcular y contabilizar, recalcular, anular, presentar, pagar y rectificar la declaración D-105 del régimen simplificado',
     'Contabilidad', false, true, NULL, NOW(), NULL, NULL);

INSERT IGNORE INTO rol_permiso (id_rol, id_permiso)
    SELECT r.id_rol, p.id_permiso
    FROM rol r
    JOIN permiso p ON p.codigo = 'D105_DECLARAR'
    WHERE r.codigo = 'ADMIN';
