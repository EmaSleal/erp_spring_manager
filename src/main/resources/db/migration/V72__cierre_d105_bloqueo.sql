-- T-073: bloqueo del cierre trimestral sin D-105 (ADR-087 §5-§6).
-- 1) El historial inmutable de períodos admite la acción CIERRE_SIN_D105 (la columna era VARCHAR(12) con CHECK de 2 valores).
-- 2) La declaración guarda el motivo con el que se confirmó contabilizar con borradores de compra pendientes.
-- 3) Permiso crítico para cerrar sin D-105 (solo ADMIN por defecto).

ALTER TABLE periodos_contables_historial DROP CHECK ck_pch_accion;
ALTER TABLE periodos_contables_historial MODIFY COLUMN accion VARCHAR(20) NOT NULL;
ALTER TABLE periodos_contables_historial
    ADD CONSTRAINT ck_pch_accion CHECK (accion IN ('CIERRE', 'REAPERTURA', 'CIERRE_SIN_D105'));

ALTER TABLE declaracion_rts ADD COLUMN motivo_borradores VARCHAR(300) NULL;

INSERT IGNORE INTO permiso
    (codigo, nombre, descripcion, categoria, es_critico, activo, create_by, create_date, update_by, update_date)
VALUES
    ('CONTABILIDAD_PERIODO_CERRAR_SIN_D105', 'Cerrar período sin D-105',
     'Cerrar marzo, junio, setiembre o diciembre sin la declaración D-105 del trimestre, con motivo obligatorio (operación crítica)',
     'Contabilidad', true, true, NULL, NOW(), NULL, NULL);

INSERT IGNORE INTO rol_permiso (id_rol, id_permiso)
    SELECT r.id_rol, p.id_permiso
    FROM rol r
    JOIN permiso p ON p.codigo = 'CONTABILIDAD_PERIODO_CERRAR_SIN_D105'
    WHERE r.codigo = 'ADMIN';
