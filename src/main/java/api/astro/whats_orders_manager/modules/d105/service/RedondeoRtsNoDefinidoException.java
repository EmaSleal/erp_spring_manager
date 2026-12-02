package api.astro.whats_orders_manager.modules.d105.service;

import java.time.LocalDate;

/**
 * El tramo de parámetros vigente no tiene la regla de redondeo (T-072, ADR-087): los tramos anteriores a T-072 la tienen
 * nula y no se supone un valor. Se trata como la falta de parámetros: no se calcula.
 */
public class RedondeoRtsNoDefinidoException extends ParametrosRtsNoDefinidosException {

    public RedondeoRtsNoDefinidoException(LocalDate fecha, LocalDate vigenteDesde) {
        super(fecha, "El tramo de parámetros del D-105 vigente desde " + vigenteDesde
            + " no tiene la regla de redondeo (COLONES o CENTIMOS). Cargue un tramo nuevo con la regla en la pantalla de "
            + "parámetros antes de calcular");
    }
}
