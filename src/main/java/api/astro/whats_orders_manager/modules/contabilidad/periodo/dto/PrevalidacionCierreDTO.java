package api.astro.whats_orders_manager.modules.contabilidad.periodo.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resultado de prevalidar el cierre de un mes (bloqueantes y totales del período). T-073: {@code bloqueoD105} indica que
 * el D-105 del trimestre bloquea el cierre y {@code puedeCerrarSinD105} que el usuario actual tiene el permiso de la
 * excepción (lo completa el controlador con {@link #conPuedeCerrarSinD105(boolean)}).
 */
public record PrevalidacionCierreDTO(
    int anio,
    int mes,
    String etiqueta,
    boolean aptoParaCerrar,
    List<String> bloqueantes,
    long cantidadAsientosContabilizados,
    BigDecimal totalDebe,
    BigDecimal totalHaber,
    boolean bloqueoD105,
    boolean puedeCerrarSinD105
) {

    public PrevalidacionCierreDTO(int anio, int mes, String etiqueta, boolean aptoParaCerrar, List<String> bloqueantes,
                                  long cantidadAsientosContabilizados, BigDecimal totalDebe, BigDecimal totalHaber) {
        this(anio, mes, etiqueta, aptoParaCerrar, bloqueantes, cantidadAsientosContabilizados, totalDebe, totalHaber,
            false, false);
    }

    public PrevalidacionCierreDTO conPuedeCerrarSinD105(boolean puede) {
        return new PrevalidacionCierreDTO(anio, mes, etiqueta, aptoParaCerrar, bloqueantes, cantidadAsientosContabilizados,
            totalDebe, totalHaber, bloqueoD105, puede);
    }
}
