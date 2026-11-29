package api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Regla extensible de prevalidación para el cierre mensual de un período contable (ADR-079 §5).
 * Cada implementación devuelve un mensaje específico de bloqueo si la regla no se cumple,
 * o {@link Optional#empty()} si el período cumple.
 */
@FunctionalInterface
public interface PrevalidacionCierre {

    Optional<String> validar(YearMonth periodo, LocalDate hoy);
}
