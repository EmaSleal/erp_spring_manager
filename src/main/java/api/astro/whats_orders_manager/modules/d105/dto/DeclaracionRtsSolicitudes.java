package api.astro.whats_orders_manager.modules.d105.dto;

import java.time.LocalDate;

/** Cuerpos de las acciones sobre la declaración D-105 (T-072). */
public final class DeclaracionRtsSolicitudes {

    private DeclaracionRtsSolicitudes() {
    }

    public record Calcular(Integer anio, Integer trimestre) {
    }

    public record Motivo(String motivo) {
    }

    public record Presentar(String numeroTribu, LocalDate fechaPresentacion) {
    }

    public record Pagar(LocalDate fechaPago, String cuentaOrigenCodigo) {
    }
}
