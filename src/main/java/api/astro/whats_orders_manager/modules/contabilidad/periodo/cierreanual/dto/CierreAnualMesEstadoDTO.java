package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;

/** Estado resumido de un mes dentro del panel «Cierre anual AAAA» (ADR-080 §5). */
public record CierreAnualMesEstadoDTO(
    int mes,
    String etiqueta,
    EstadoPeriodoContable estado,
    boolean tieneAsientos
) {}
