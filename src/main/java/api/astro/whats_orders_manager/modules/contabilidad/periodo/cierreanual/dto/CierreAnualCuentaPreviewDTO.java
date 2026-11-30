package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto;

import java.math.BigDecimal;

/** Línea de cuenta de resultado en la vista previa del cierre anual (ADR-080 §5). */
public record CierreAnualCuentaPreviewDTO(
    Long cuentaId,
    String codigo,
    String nombre,
    String tipo,
    BigDecimal saldoPorNaturaleza,
    BigDecimal montoDebeCierre,
    BigDecimal montoHaberCierre
) {}
