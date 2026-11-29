package api.astro.whats_orders_manager.modules.contabilidad.periodo.dto;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.AccionPeriodoContable;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Registro de la bitácora inmutable de cierres y reaperturas. */
public record PeriodoHistorialDTO(
    Long id,
    int anio,
    int mes,
    String etiqueta,
    AccionPeriodoContable accion,
    Integer usuarioId,
    String usuarioNombre,
    LocalDateTime fechaHora,
    String motivo,
    BigDecimal totalDebe,
    BigDecimal totalHaber,
    Integer cantidadAsientos
) {}
