package api.astro.whats_orders_manager.modules.seguridad.enums;

/**
 * ============================================================================
 * PERMISOS DEL SISTEMA
 * ERP Orders Manager
 * ============================================================================
 * Enum que define todos los permisos granulares del sistema.
 * Cada permiso representa una acción específica que puede realizar un usuario.
 * 
 * @version 1.0 - Sprint 4
 * @since 22/12/2025
 * ============================================================================
 */
public enum Permiso {
    
    // ==================== FACTURACIÓN ====================
    
    FACTURA_VER("Ver facturas", "Visualizar listado y detalle de facturas"),
    FACTURA_CREAR("Crear facturas", "Generar nuevas facturas de venta"),
    FACTURA_EDITAR("Editar facturas", "Modificar facturas existentes (solo si estado = PENDIENTE)"),
    FACTURA_ELIMINAR("Eliminar facturas", "Eliminar facturas del sistema"),
    FACTURA_ANULAR("Anular facturas", "Anular facturas pagadas/completadas"),
    FACTURA_EXPORTAR("Exportar facturas", "Exportar facturas a PDF/Excel"),
    FACTURA_ENVIAR_EMAIL("Enviar facturas", "Enviar facturas por email a clientes"),
    COMPROBANTE_REENVIAR_CORREO("Reenviar comprobante por correo", "Reenviar por correo al cliente el PDF, el XML firmado y la respuesta de Hacienda de un comprobante aceptado"),
    
    // ==================== CLIENTES ====================
    
    CLIENTE_VER("Ver clientes", "Visualizar listado y detalle de clientes"),
    CLIENTE_CREAR("Crear clientes", "Registrar nuevos clientes"),
    CLIENTE_EDITAR("Editar clientes", "Modificar información de clientes"),
    CLIENTE_ELIMINAR("Eliminar clientes", "Eliminar clientes del sistema"),
    CLIENTE_EXPORTAR("Exportar clientes", "Exportar listado de clientes"),
    
    // ==================== PRODUCTOS ====================
    
    PRODUCTO_VER("Ver productos", "Visualizar catálogo de productos"),
    PRODUCTO_CREAR("Crear productos", "Agregar nuevos productos al catálogo"),
    PRODUCTO_EDITAR("Editar productos", "Modificar información de productos"),
    PRODUCTO_ELIMINAR("Eliminar productos", "Eliminar productos del catálogo"),
    PRODUCTO_AJUSTAR_INVENTARIO("Ajustar inventario", "Modificar cantidades en stock"),
    PRODUCTO_EXPORTAR("Exportar productos", "Exportar catálogo de productos"),
    
    // ==================== REPORTES ====================
    
    REPORTE_VENTAS("Reporte de ventas", "Ver reporte de ventas y gráficas"),
    REPORTE_PRODUCTOS("Reporte de productos", "Ver reporte de productos más vendidos"),
    REPORTE_CLIENTES("Reporte de clientes", "Ver reporte de clientes frecuentes"),
    REPORTE_DASHBOARD("Dashboard", "Acceso al dashboard principal"),
    REPORTE_EXPORTAR_PDF("Exportar PDF", "Exportar reportes a PDF"),
    REPORTE_EXPORTAR_EXCEL("Exportar Excel", "Exportar reportes a Excel"),
    REPORTE_EXPORTAR_CSV("Exportar CSV", "Exportar reportes a CSV"),
    REPORTE_D105_VER("Ver el D-105", "Ver el cálculo trimestral y la vista previa mensual del D-105 del régimen simplificado"),
    D105_DECLARAR("Declarar el D-105", "Calcular y contabilizar, recalcular, anular, presentar, pagar y rectificar la declaración D-105 del régimen simplificado"),
    
    // ==================== CONFIGURACIÓN ====================
    
    CONFIG_VER("Ver configuración", "Visualizar configuración del sistema"),
    CONFIG_EDITAR_EMPRESA("Editar empresa", "Modificar datos de la empresa"),
    CONFIG_EDITAR_FACTURACION("Editar facturación", "Modificar configuración de facturación"),
    CONFIG_EDITAR_EMAIL("Editar email", "Modificar configuración de email"),
    CONFIG_EDITAR_WHATSAPP("Editar WhatsApp", "Modificar configuración de WhatsApp"),
    
    // ==================== NOTIFICACIONES ====================
    
    NOTIFICACION_VER("Ver notificaciones", "Ver notificaciones del sistema"),
    NOTIFICACION_CREAR("Crear notificaciones", "Enviar notificaciones manuales"),
    NOTIFICACION_MARCAR_LEIDA("Marcar leída", "Marcar notificaciones como leídas"),
    NOTIFICACION_ELIMINAR("Eliminar notificaciones", "Eliminar notificaciones"),
    NOTIFICACION_CONFIGURAR("Configurar notificaciones", "Gestionar preferencias de notificación"),
    
    // ==================== USUARIOS (ADMIN) ====================
    
    USUARIO_VER("Ver usuarios", "Visualizar listado de usuarios"),
    USUARIO_CREAR("Crear usuarios", "Registrar nuevos usuarios"),
    USUARIO_EDITAR("Editar usuarios", "Modificar información de usuarios"),
    USUARIO_ELIMINAR("Eliminar usuarios", "Eliminar usuarios del sistema"),
    USUARIO_BLOQUEAR("Bloquear usuarios", "Bloquear/desbloquear usuarios"),
    USUARIO_CAMBIAR_ROL("Cambiar rol", "Modificar rol de usuarios"),
    USUARIO_VER_ACTIVIDAD("Ver actividad", "Ver registro de actividades de usuarios"),
    USUARIO_RESETEAR_PASSWORD("Resetear contraseña", "Forzar cambio de contraseña"),
    
    // ==================== PAGOS ====================
    
    PAGO_VER("Ver pagos", "Visualizar listado y detalle de pagos"),
    PAGO_CREAR("Crear pagos", "Registrar nuevos pagos de clientes"),
    PAGO_EDITAR("Editar pagos", "Modificar pagos pendientes"),
    PAGO_ELIMINAR("Eliminar pagos", "Eliminar pagos en borrador"),
    PAGO_CONFIRMAR("Confirmar pagos", "Confirmar pagos y generar asiento contable"),
    PAGO_ANULAR("Anular pagos", "Anular pagos confirmados (operación crítica)"),
    PAGO_CONCILIAR("Conciliar pagos", "Marcar pagos como conciliados"),
    PAGO_ESTADO_CUENTA("Estado de cuenta", "Ver estado de cuenta de clientes"),
    SALDO_FAVOR_DEVOLUCION_APROBAR("Aprobar devoluciones de saldo a favor",
        "Aprobar, rechazar y pagar devoluciones en dinero de saldos a favor de clientes (operación crítica)"),
    
    // ==================== CONTABILIDAD ====================
    
    CONTABILIDAD_VER("Ver contabilidad", "Visualizar plan de cuentas y asientos contables"),
    CONTABILIDAD_CREAR("Crear registros contables", "Crear cuentas contables y asientos en borrador"),
    CONTABILIDAD_EDITAR("Editar contabilidad", "Modificar cuentas y asientos en borrador"),
    CONTABILIDAD_ELIMINAR("Eliminar registros contables", "Eliminar cuentas sin movimientos y asientos en borrador"),
    CONTABILIDAD_CONTABILIZAR("Contabilizar asientos", "Cambiar asientos de borrador a contabilizado"),
    CONTABILIDAD_ANULAR("Anular asientos", "Anular asientos contabilizados (operación crítica)"),
    CONTABILIDAD_REPORTES("Reportes contables", "Ver reportes financieros: Balance, Estado de Resultados, Libro Mayor"),
    CONTABILIDAD_PERIODO_CERRAR("Cerrar períodos contables", "Prevalidar y cerrar períodos contables mensuales (operación crítica)"),
    CONTABILIDAD_PERIODO_REABRIR("Reabrir períodos contables", "Reabrir el último período contable cerrado con motivo obligatorio (operación crítica)"),
    CONTABILIDAD_PERIODO_CERRAR_SIN_D105("Cerrar período sin D-105", "Cerrar marzo, junio, setiembre o diciembre sin la declaración D-105 del trimestre, con motivo obligatorio (operación crítica)"),
    
    // ==================== INVENTARIO ====================

    INVENTARIO_VER("Ver inventario", "Visualizar stock, kardex y lotes"),
    INVENTARIO_AJUSTAR("Ajustar inventario", "Crear y aprobar ajustes de inventario"),

    // ==================== PROVEEDORES ====================

    PROVEEDOR_VER("Ver proveedores", "Visualizar listado y detalle de proveedores"),
    PROVEEDOR_CREAR("Crear proveedores", "Registrar nuevos proveedores"),
    PROVEEDOR_EDITAR("Editar proveedores", "Modificar información de proveedores"),
    PROVEEDOR_ELIMINAR("Eliminar proveedores", "Eliminar proveedores del sistema"),

    // ==================== ÓRDENES DE COMPRA ====================

    ORDEN_COMPRA_VER("Ver órdenes de compra", "Visualizar listado y detalle de órdenes de compra"),
    ORDEN_COMPRA_CREAR("Crear órdenes de compra", "Generar nuevas órdenes de compra"),
    ORDEN_COMPRA_APROBAR("Aprobar órdenes de compra", "Aprobar órdenes de compra pendientes"),
    ORDEN_COMPRA_CANCELAR("Cancelar órdenes de compra", "Cancelar órdenes de compra"),

    // ==================== CUENTAS POR PAGAR ====================

    CUENTA_PAGAR_VER("Ver cuentas por pagar", "Visualizar cuentas por pagar a proveedores"),
    CUENTA_PAGAR_CREAR("Crear cuentas por pagar", "Registrar cuentas por pagar a proveedores"),
    CUENTA_PAGAR_REGISTRAR_PAGO("Registrar pago a proveedor", "Registrar pagos de cuentas por pagar"),
    CUENTA_PAGAR_ANULAR("Anular cuentas por pagar", "Anular cuentas por pagar sin pagos activos (operación crítica)"),
    CUENTA_PAGAR_BORRADORES_GESTIONAR("Gestionar borradores de compra", "Ver, completar, confirmar y descartar los borradores de compra que envía el bot gastos_entradas"),
    INTEGRACION_GASTOS_COMPRAS_CREAR("Integración gastos_entradas: crear compras", "Único permiso del usuario técnico del bot gastos_entradas: enviar compras a /api/integraciones/gastos/compras"),
    REGIMEN_TRIBUTARIO_GESTIONAR("Gestionar el régimen tributario", "Agregar, corregir y borrar tramos futuros del régimen tributario con vigencia (operación crítica)"),
    REGIMEN_PARAMETROS_RTS_GESTIONAR("Gestionar los parámetros del D-105", "Crear, corregir y borrar tramos futuros de parámetros del D-105 (factores, cuentas de compra y base) (operación crítica)"),
    REGIMEN_TOPE_COMPRAS_GESTIONAR("Gestionar el tope de compras del RTS", "Registrar y corregir por año el salario base, el multiplicador y los umbrales del tope de compras del régimen simplificado (operación crítica)"),
    PRORRATA_IVA_GESTIONAR("Gestionar la prorrata del IVA", "Registrar y corregir el porcentaje provisional de prorrata del IVA por año (operación crítica)"),

    // ==================== AUDITORÍA ====================

    AUDITORIA_VER("Ver auditoría", "Acceso al registro de auditoría"),
    AUDITORIA_EXPORTAR("Exportar auditoría", "Exportar logs de auditoría"),
    
    // ==================== SISTEMA ====================

    SISTEMA_VER_LOGS("Ver logs", "Acceso a logs del sistema"),
    SISTEMA_BACKUP("Backup", "Realizar respaldos del sistema"),
    SISTEMA_MANTENIMIENTO("Mantenimiento", "Poner sistema en modo mantenimiento"),

    // ==================== RECURSOS HUMANOS ====================

    RRHH_VER("Ver RRHH", "Visualizar módulo de Recursos Humanos"),
    RRHH_CREAR_EMPLEADO("Crear empleado", "Registrar nuevos empleados"),
    RRHH_EDITAR_EMPLEADO("Editar empleado", "Modificar información de empleados"),
    RRHH_BAJA_EMPLEADO("Dar de baja empleado", "Dar de baja definitiva a empleados"),
    RRHH_GESTIONAR_CONTRATOS("Gestionar contratos", "Crear y terminar contratos de empleados"),
    RRHH_GESTIONAR_AUSENCIAS("Gestionar ausencias", "Registrar y aprobar ausencias de empleados"),

    // Spec-aligned aliases used in EmpleadoRestController and MatrizPermisos
    RRHH_GESTIONAR_EMPLEADOS("Gestionar empleados", "CRUD completo de empleados"),
    RRHH_APROBAR_AUSENCIAS("Aprobar ausencias", "Aprobar solicitudes de ausencia"),
    RRHH_VER_CATALOGO_SALARIAL("Ver catálogo salarial", "Consultar salarios mínimos y parámetros CCSS"),
    RRHH_GESTIONAR_CATALOGO_SALARIAL("Gestionar catálogo salarial", "Actualizar catálogos salariales y CCSS"),

    // ==================== NÓMINA ====================

    NOMINA_VER("Ver nómina", "Visualizar nóminas y sus detalles por empleado"),
    NOMINA_CREAR("Crear nómina", "Crear nuevas nóminas para un período"),
    NOMINA_CALCULAR("Calcular nómina", "Ejecutar el cálculo bruto-neto de una nómina en BORRADOR"),
    NOMINA_APROBAR("Aprobar nómina", "Aprobar nóminas calculadas para contabilización"),
    NOMINA_CONTABILIZAR("Contabilizar nómina", "Generar asiento contable de una nómina aprobada (operación crítica)"),
    NOMINA_ANULAR("Anular nómina", "Anular nóminas en BORRADOR o CALCULADA (operación crítica)");
    
    private final String nombre;
    private final String descripcion;
    
    Permiso(String nombre, String descripcion) {
        this.nombre = nombre;
        this.descripcion = descripcion;
    }
    
    public String getNombre() {
        return nombre;
    }
    
    public String getDescripcion() {
        return descripcion;
    }
    
    /**
     * Obtiene la categoría del permiso basado en su prefijo
     */
    public String getCategoria() {
        String name = this.name();
        if (name.startsWith("FACTURA_") || name.startsWith("COMPROBANTE_")) return "Facturación";
        if (name.startsWith("CLIENTE_")) return "Clientes";
        if (name.startsWith("PRODUCTO_")) return "Productos";
        if (name.startsWith("PAGO_")) return "Pagos";
        if (name.startsWith("CONTABILIDAD_")) return "Contabilidad";
        if (name.startsWith("INVENTARIO_")) return "Inventario";
        if (name.startsWith("PROVEEDOR_")) return "Proveedores";
        if (name.startsWith("ORDEN_COMPRA_")) return "Órdenes de Compra";
        if (name.startsWith("CUENTA_PAGAR_")) return "Cuentas por Pagar";
        if (name.startsWith("PRORRATA_")) return "Contabilidad";
        if (name.startsWith("D105_")) return "Contabilidad";
        if (name.startsWith("REPORTE_")) return "Reportes";
        if (name.startsWith("CONFIG_")) return "Configuración";
        if (name.startsWith("REGIMEN_")) return "Configuración";
        if (name.startsWith("NOTIFICACION_")) return "Notificaciones";
        if (name.startsWith("SALDO_FAVOR_")) return "Pagos";
        if (name.startsWith("USUARIO_")) return "Usuarios";
        if (name.startsWith("AUDITORIA_")) return "Auditoría";
        if (name.startsWith("SISTEMA_")) return "Sistema";
        if (name.startsWith("RRHH_")) return "Recursos Humanos";
        if (name.startsWith("NOMINA_")) return "Nomina";
        if (name.startsWith("INTEGRACION_")) return "Integraciones";
        return "Otros";
    }
    
    /**
     * Verifica si el permiso es crítico (requiere admin)
     */
    public boolean esCritico() {
        return this.name().startsWith("USUARIO_") || 
               this.name().startsWith("SISTEMA_") ||
               this.name().startsWith("AUDITORIA_") ||
               this == CONFIG_EDITAR_EMPRESA ||
               this == FACTURA_ELIMINAR ||
               this == FACTURA_ANULAR ||
               this == PAGO_ANULAR ||
               this == CUENTA_PAGAR_ANULAR ||
               this == PRORRATA_IVA_GESTIONAR ||
               this == REGIMEN_TRIBUTARIO_GESTIONAR ||
               this == REGIMEN_TOPE_COMPRAS_GESTIONAR ||
               this == REGIMEN_PARAMETROS_RTS_GESTIONAR ||
               this == SALDO_FAVOR_DEVOLUCION_APROBAR ||
               this == CONTABILIDAD_ELIMINAR ||
               this == CONTABILIDAD_ANULAR ||
               this == CONTABILIDAD_PERIODO_CERRAR ||
               this == CONTABILIDAD_PERIODO_REABRIR ||
               this == CONTABILIDAD_PERIODO_CERRAR_SIN_D105 ||
               this == NOMINA_CONTABILIZAR ||
               this == NOMINA_ANULAR;
    }
}
