package api.astro.whats_orders_manager.modules.compras.model;

/**
 * Motivos de un borrador de compra: lista cerrada del contrato gastos_entradas v1 (docs/diseno/CONTRATO_INTEGRACION_GASTOS_ENTRADAS.md
 * §5, ADR-085). El orden es el del contrato y es el orden en que se informan. {@link #REGLA_ERP}: la compra pasó las reglas del
 * contrato pero la rechazó una regla del ERP (fecha futura, tratamiento de IVA no fijado, régimen sin tramo...); el texto de esa
 * regla queda en la observación del borrador y no viaja al bot (T-071, revisión 1).
 */
public enum MotivoBorradorCompra {
    SIN_IDENTIFICACION,
    PROVEEDOR_NO_ENCONTRADO,
    SIN_FECHA,
    SIN_COMPROBANTE,
    SIN_LINEAS,
    LINEA_SIN_TARIFA,
    SUMA_NO_CUADRA,
    CLAVE_NO_COINCIDE,
    PERIODO_CERRADO,
    REGLA_ERP
}
