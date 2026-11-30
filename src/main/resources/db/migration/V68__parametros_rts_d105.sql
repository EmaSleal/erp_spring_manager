-- T-070 (ADR-075, ADR-084): parámetros del D-105 por vigencia. Un tramo rige desde vigente_desde hasta el día anterior al
-- del siguiente. Sin valores por defecto: no se inserta ningún tramo, factor ni cuenta; los factores se cargan desde la
-- pantalla de parámetros cuando el contador los confirme.

CREATE TABLE parametro_rts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    vigente_desde DATE NOT NULL,
    factor_renta DECIMAL(10,6) NOT NULL,
    base_con_iva TINYINT(1) NOT NULL,
    nota VARCHAR(500) NULL,
    usuario_id INT NULL,
    fecha_registro DATETIME NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_parametro_rts_desde UNIQUE (vigente_desde)
);

CREATE TABLE parametro_rts_categoria (
    id BIGINT NOT NULL AUTO_INCREMENT,
    parametro_rts_id BIGINT NOT NULL,
    categoria VARCHAR(20) NOT NULL,
    factor DECIMAL(10,6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_parametro_rts_categoria_tramo FOREIGN KEY (parametro_rts_id) REFERENCES parametro_rts (id) ON DELETE CASCADE,
    CONSTRAINT uk_parametro_rts_categoria UNIQUE (parametro_rts_id, categoria),
    CONSTRAINT ck_parametro_rts_categoria CHECK (categoria IN ('CAT_13', 'CAT_2', 'CAT_1', 'CAT_4', 'EXENTAS', 'PROVEEDOR_RTS'))
);

CREATE TABLE parametro_rts_cuenta (
    id BIGINT NOT NULL AUTO_INCREMENT,
    parametro_rts_id BIGINT NOT NULL,
    codigo_raiz VARCHAR(30) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_parametro_rts_cuenta_tramo FOREIGN KEY (parametro_rts_id) REFERENCES parametro_rts (id) ON DELETE CASCADE,
    CONSTRAINT uk_parametro_rts_cuenta UNIQUE (parametro_rts_id, codigo_raiz)
);

INSERT IGNORE INTO permiso
    (codigo, nombre, descripcion, categoria, es_critico, activo, create_by, create_date, update_by, update_date)
VALUES
    ('REPORTE_D105_VER', 'Ver el D-105',
     'Ver el cálculo trimestral y la vista previa mensual del D-105 del régimen simplificado',
     'Reportes', false, true, NULL, NOW(), NULL, NULL),
    ('REGIMEN_PARAMETROS_RTS_GESTIONAR', 'Gestionar los parámetros del D-105',
     'Crear, corregir y borrar tramos futuros de parámetros del D-105 (factores, cuentas de compra y base) (operación crítica)',
     'Configuración', true, true, NULL, NOW(), NULL, NULL);

INSERT IGNORE INTO rol_permiso (id_rol, id_permiso)
    SELECT r.id_rol, p.id_permiso
    FROM rol r
    JOIN permiso p ON p.codigo IN ('REPORTE_D105_VER', 'REGIMEN_PARAMETROS_RTS_GESTIONAR')
    WHERE r.codigo = 'ADMIN';
