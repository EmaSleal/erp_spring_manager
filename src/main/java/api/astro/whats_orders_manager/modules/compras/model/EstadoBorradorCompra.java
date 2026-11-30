package api.astro.whats_orders_manager.modules.compras.model;

/** Estado de un borrador de compra (T-071, ADR-077 §4): solo PENDIENTE se modifica; CONFIRMADO y DESCARTADO son finales. */
public enum EstadoBorradorCompra {
    PENDIENTE,
    CONFIRMADO,
    DESCARTADO
}
