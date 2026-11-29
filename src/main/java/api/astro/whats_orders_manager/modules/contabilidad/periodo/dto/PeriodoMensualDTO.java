package api.astro.whats_orders_manager.modules.contabilidad.periodo.dto;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Resumen de un mes en la pantalla /contabilidad/periodos. */
public record PeriodoMensualDTO(
    Long id,
    int anio,
    int mes,
    String etiqueta,
    EstadoPeriodoContable estado,
    long cantidadAsientos,
    long cantidadBorradores,
    BigDecimal totalDebe,
    BigDecimal totalHaber,
    LocalDateTime fechaCierre,
    String cerradoPorNombre,
    LocalDateTime fechaReapertura,
    String motivoReapertura,
    boolean puedeCerrar,
    boolean puedeReabrir
) {}
