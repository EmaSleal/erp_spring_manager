-- T-071 (ADR-077 §3-4, ADR-085, ADR-086): endpoint del bot gastos_entradas.
-- 1. Usuario técnico: columna tecnico (no puede iniciar sesión web) y rol INTEGRACION_GASTOS con un único permiso.
-- 2. Tokens de integración: solo el hash SHA-256 (hex), nunca el token en claro.
-- 3. Borradores de compra y sus líneas (no generan asiento, CxP, tope ni D-105 hasta confirmarse).
-- 4. Registro de origen externo: índice único (origen_externo, origen_externo_id) compartido por CxP y borradores.

ALTER TABLE usuario ADD COLUMN tecnico TINYINT(1) NULL DEFAULT 0;

CREATE TABLE token_integracion (
    id BIGINT NOT NULL AUTO_INCREMENT,
    nombre VARCHAR(100) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    usuario_id INT NOT NULL,
    activo TINYINT(1) NOT NULL,
    creado_en DATETIME NOT NULL,
    creado_por_id INT NULL,
    ultimo_uso DATETIME NULL,
    desactivado_en DATETIME NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_token_integracion_hash UNIQUE (token_hash),
    CONSTRAINT fk_token_integracion_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id_usuario)
);

CREATE TABLE borrador_compra (
    id BIGINT NOT NULL AUTO_INCREMENT,
    estado VARCHAR(12) NOT NULL,
    origen_externo VARCHAR(40) NOT NULL,
    origen_externo_id VARCHAR(128) NOT NULL,
    recibido_en DATETIME NOT NULL,
    fecha_recepcion DATE NOT NULL,
    identificacion VARCHAR(12) NULL,
    nombre_proveedor VARCHAR(200) NOT NULL,
    proveedor_id BIGINT NULL,
    clave_comprobante VARCHAR(50) NULL,
    consecutivo VARCHAR(20) NULL,
    fecha_comprobante DATE NULL,
    moneda VARCHAR(3) NOT NULL,
    subtotal DECIMAL(15,2) NOT NULL,
    descuento DECIMAL(15,2) NOT NULL,
    iva DECIMAL(15,2) NOT NULL,
    total DECIMAL(15,2) NOT NULL,
    motivos VARCHAR(300) NOT NULL,
    observacion VARCHAR(300) NULL,
    datos_json TEXT NOT NULL,
    adjunto_ruta VARCHAR(120) NULL,
    adjunto_nombre_original VARCHAR(255) NULL,
    adjunto_tipo VARCHAR(100) NULL,
    cuenta_por_pagar_id BIGINT NULL,
    motivo_descarte VARCHAR(300) NULL,
    resuelto_por_id INT NULL,
    resuelto_en DATETIME NULL,
    creado_en DATETIME NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_borrador_compra_origen UNIQUE (origen_externo, origen_externo_id),
    CONSTRAINT fk_borrador_compra_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedores (id),
    CONSTRAINT fk_borrador_compra_cxp FOREIGN KEY (cuenta_por_pagar_id) REFERENCES cuentas_por_pagar (id),
    CONSTRAINT ck_borrador_compra_estado CHECK (estado IN ('PENDIENTE', 'CONFIRMADO', 'DESCARTADO'))
);

CREATE INDEX idx_borrador_compra_estado_fecha ON borrador_compra (estado, fecha_comprobante);

CREATE TABLE borrador_compra_linea (
    id BIGINT NOT NULL AUTO_INCREMENT,
    borrador_compra_id BIGINT NOT NULL,
    numero_linea INT NOT NULL,
    descripcion VARCHAR(300) NULL,
    tarifa_codigo VARCHAR(2) NULL,
    base DECIMAL(15,2) NOT NULL,
    iva DECIMAL(15,2) NOT NULL,
    total DECIMAL(15,2) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_borrador_compra_linea_borrador FOREIGN KEY (borrador_compra_id) REFERENCES borrador_compra (id) ON DELETE CASCADE
);

CREATE TABLE compra_origen_externo (
    id BIGINT NOT NULL AUTO_INCREMENT,
    origen_externo VARCHAR(40) NOT NULL,
    origen_externo_id VARCHAR(128) NOT NULL,
    estado VARCHAR(12) NOT NULL,
    cuenta_por_pagar_id BIGINT NULL,
    borrador_compra_id BIGINT NULL,
    respuesta VARCHAR(2000) NOT NULL,
    creado_en DATETIME NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_compra_origen_externo UNIQUE (origen_externo, origen_externo_id),
    CONSTRAINT fk_compra_origen_cxp FOREIGN KEY (cuenta_por_pagar_id) REFERENCES cuentas_por_pagar (id),
    CONSTRAINT fk_compra_origen_borrador FOREIGN KEY (borrador_compra_id) REFERENCES borrador_compra (id)
);

INSERT IGNORE INTO permiso
    (codigo, nombre, descripcion, categoria, es_critico, activo, create_by, create_date, update_by, update_date)
VALUES
    ('INTEGRACION_GASTOS_COMPRAS_CREAR', 'Integración gastos_entradas: crear compras',
     'Único permiso del usuario técnico del bot gastos_entradas: enviar compras a /api/integraciones/gastos/compras',
     'Integraciones', false, true, NULL, NOW(), NULL, NULL),
    ('CUENTA_PAGAR_BORRADORES_GESTIONAR', 'Gestionar borradores de compra',
     'Ver, completar, confirmar y descartar los borradores de compra que envía el bot gastos_entradas',
     'Cuentas por Pagar', false, true, NULL, NOW(), NULL, NULL);

INSERT IGNORE INTO rol (codigo, nombre, descripcion, activo, create_by, create_date, update_by, update_date)
VALUES ('INTEGRACION_GASTOS', 'Integración gastos_entradas',
        'Rol del usuario técnico del bot gastos_entradas: solo INTEGRACION_GASTOS_COMPRAS_CREAR', true, NULL, NOW(), NULL, NULL);

INSERT IGNORE INTO rol_permiso (id_rol, id_permiso)
    SELECT r.id_rol, p.id_permiso
    FROM rol r
    JOIN permiso p ON p.codigo = 'INTEGRACION_GASTOS_COMPRAS_CREAR'
    WHERE r.codigo = 'INTEGRACION_GASTOS';

INSERT IGNORE INTO rol_permiso (id_rol, id_permiso)
    SELECT r.id_rol, p.id_permiso
    FROM rol r
    JOIN permiso p ON p.codigo = 'CUENTA_PAGAR_BORRADORES_GESTIONAR'
    WHERE r.codigo = 'ADMIN';
