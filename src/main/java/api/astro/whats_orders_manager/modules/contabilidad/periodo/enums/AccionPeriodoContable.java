package api.astro.whats_orders_manager.modules.contabilidad.periodo.enums;

/**
 * Acción registrada en el historial inmutable de períodos contables (ADR-079 §1d).
 */
public enum AccionPeriodoContable {
    CIERRE,
    REAPERTURA,
    /** Cierre de marzo, junio, setiembre o diciembre sin D-105 del trimestre, con motivo obligatorio (T-073, ADR-087 §5). */
    CIERRE_SIN_D105
}
