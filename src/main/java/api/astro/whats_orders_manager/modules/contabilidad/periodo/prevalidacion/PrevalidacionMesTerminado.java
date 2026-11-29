package api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Impide cerrar el mes en curso o un mes futuro (ADR-079 §1e): no existe confirmación para forzarlo.
 */
@Component
@Order(10)
public class PrevalidacionMesTerminado implements PrevalidacionCierre {

    @Override
    public Optional<String> validar(YearMonth periodo, LocalDate hoy) {
        YearMonth mesActual = YearMonth.from(hoy);
        if (!periodo.isBefore(mesActual)) {
            return Optional.of("No se puede cerrar el periodo "
                + PeriodoContableCerradoException.formatearPeriodo(periodo)
                + " porque el mes aún no ha terminado");
        }
        return Optional.empty();
    }
}
