package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Registro de historial de cierre anual y sus reversiones. */
public record CierreAnualHistorialDTO(
    Long id,
    int anio,
    EstadoCierreAnual estado,
    BigDecimal resultadoNeto,
    String asientoCierreNumero,
    String asientoTrasladoNumero,
    String asientoReversionCierreNumero,
    String asientoReversionTrasladoNumero,
    String cerradoPorNombre,
    LocalDateTime fechaCierre,
    String revertidoPorNombre,
    LocalDateTime fechaReversion,
    String motivoReversion
) {}
