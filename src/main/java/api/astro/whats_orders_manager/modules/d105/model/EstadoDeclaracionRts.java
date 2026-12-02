package api.astro.whats_orders_manager.modules.d105.model;

/** Ciclo de la declaración D-105 (T-072, ADR-087): CALCULADA → PRESENTADA → PAGADA; ANULADA solo desde CALCULADA. */
public enum EstadoDeclaracionRts {
    CALCULADA,
    PRESENTADA,
    PAGADA,
    ANULADA
}
