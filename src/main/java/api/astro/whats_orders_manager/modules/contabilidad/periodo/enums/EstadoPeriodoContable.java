package api.astro.whats_orders_manager.modules.contabilidad.periodo.enums;

/**
 * Estado de un período contable mensual (ADR-079 §1a).
 * Un mes sin fila en {@code periodos_contables} se considera {@link #ABIERTO}.
 */
public enum EstadoPeriodoContable {
    ABIERTO,
    CERRADO
}
