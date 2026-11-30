package api.astro.whats_orders_manager.modules.contabilidad.periodo.enums;

/**
 * Política que aplica cuando la fecha contable de un asiento cae en un período cerrado (ADR-079 §3).
 * <ul>
 *   <li>{@link #RECHAZAR}: lanza {@code PeriodoContableCerradoException} (HTTP 409) — asientos manuales,
 *       ventas, cobros, pagos a proveedor, saldos a favor, nómina y reversiones.</li>
 *   <li>{@link #CORRER_A_PRIMER_ABIERTO}: desplaza la fecha contable al día 1 del primer período abierto,
 *       conservando la fecha original y el motivo en el asiento — notas de crédito, facturas sustitutas y CxP/compras.</li>
 *   <li>{@link #EXCEPCION_CIERRE_ANUAL}: excepción estrecha reservada exclusivamente a {@code CierreAnualService}
 *       para sus asientos fechados 31-12-N y 01-01-(N+1) (ADR-080 §3e, ADR-083 §4).</li>
 * </ul>
 */
public enum PoliticaPeriodoCerrado {
    RECHAZAR,
    CORRER_A_PRIMER_ABIERTO,
    EXCEPCION_CIERRE_ANUAL
}
