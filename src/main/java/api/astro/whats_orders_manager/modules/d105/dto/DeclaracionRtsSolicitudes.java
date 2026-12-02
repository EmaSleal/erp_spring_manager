package api.astro.whats_orders_manager.modules.d105.dto;

import java.time.LocalDate;

/** Cuerpos de las acciones sobre la declaración D-105 (T-072). */
public final class DeclaracionRtsSolicitudes {

    private DeclaracionRtsSolicitudes() {
    }

    /** {@code confirmarBorradores} y {@code motivoBorradores} solo cuentan si el trimestre tiene borradores de compra pendientes. */
    public record Calcular(Integer anio, Integer trimestre, Boolean confirmarBorradores, String motivoBorradores) {
        public Calcular(Integer anio, Integer trimestre) {
            this(anio, trimestre, null, null);
        }
    }

    public record Motivo(String motivo) {
    }

    public record Presentar(String numeroTribu, LocalDate fechaPresentacion) {
    }

    public record Pagar(LocalDate fechaPago, String cuentaOrigenCodigo) {
    }
}
