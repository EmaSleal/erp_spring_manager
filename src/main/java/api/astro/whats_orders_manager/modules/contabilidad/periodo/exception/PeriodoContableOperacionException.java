package api.astro.whats_orders_manager.modules.contabilidad.periodo.exception;

import java.util.List;

/**
 * Error de regla de negocio al cerrar o reabrir un período contable (prevalidaciones bloqueantes,
 * intento de reabrir un mes que no es el último cerrado, etc.). Traducida a HTTP 409 Conflict.
 */
public class PeriodoContableOperacionException extends IllegalStateException {

    private final List<String> errores;

    public PeriodoContableOperacionException(String mensaje) {
        super(mensaje);
        this.errores = List.of(mensaje);
    }

    public PeriodoContableOperacionException(List<String> errores) {
        super(String.join("; ", errores));
        this.errores = List.copyOf(errores);
    }

    public List<String> getErrores() {
        return errores;
    }
}
