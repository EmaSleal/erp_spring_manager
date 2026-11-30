package api.astro.whats_orders_manager.modules.compras.service;

/** Un borrador confirmado o descartado no se modifica (T-071 criterio 13): 409. */
public class BorradorNoModificableException extends RuntimeException {
    public BorradorNoModificableException() {
        super("El borrador ya fue confirmado o descartado y no se puede modificar");
    }
}
