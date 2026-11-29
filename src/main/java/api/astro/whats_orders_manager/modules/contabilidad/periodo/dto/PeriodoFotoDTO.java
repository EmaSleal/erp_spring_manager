package api.astro.whats_orders_manager.modules.contabilidad.periodo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Fila de la foto de totales guardada al cerrar un período. */
public record PeriodoFotoDTO(
    Long cuentaId,
    String cuentaCodigo,
    String cuentaNombre,
    boolean esTotalGeneral,
    BigDecimal totalDebe,
    BigDecimal totalHaber,
    BigDecimal saldo,
    BigDecimal saldoDeudor,
    BigDecimal saldoAcreedor,
    LocalDateTime fechaFoto
) {}
