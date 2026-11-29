package api.astro.whats_orders_manager.modules.contabilidad.periodo.dto;

import java.math.BigDecimal;
import java.util.List;

/** Resultado de prevalidar el cierre de un mes (bloqueantes y totales del período). */
public record PrevalidacionCierreDTO(
    int anio,
    int mes,
    String etiqueta,
    boolean aptoParaCerrar,
    List<String> bloqueantes,
    long cantidadAsientosContabilizados,
    BigDecimal totalDebe,
    BigDecimal totalHaber
) {}
