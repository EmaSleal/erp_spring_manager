package api.astro.whats_orders_manager.modules.d105.service;

/** La acción no es válida para el estado actual de la declaración o del trimestre (409, T-072). */
public class DeclaracionRtsConflictoException extends IllegalStateException {

    public DeclaracionRtsConflictoException(String mensaje) {
        super(mensaje);
    }
}
