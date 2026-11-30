package api.astro.whats_orders_manager.modules.d105.service;

import java.time.LocalDate;

/** No hay tramo de parámetros del D-105 para la fecha: no se calcula con valores supuestos (T-070, ADR-075). */
public class ParametrosRtsNoDefinidosException extends IllegalStateException {

    private final LocalDate fecha;

    public ParametrosRtsNoDefinidosException(LocalDate fecha) {
        super("Faltan los parámetros del D-105 (factores, cuentas de compra y base) para la fecha " + fecha
            + ". Regístrelos en la pantalla de parámetros antes de calcular");
        this.fecha = fecha;
    }

    public LocalDate getFecha() {
        return fecha;
    }
}
