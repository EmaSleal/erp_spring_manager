package api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Impide cerrar un mes mientras existan asientos en estado BORRADOR en ese período (ADR-079 §5).
 */
@Component
@Order(30)
@RequiredArgsConstructor
public class PrevalidacionSinBorradores implements PrevalidacionCierre {

    private final AsientoContableRepository asientoRepository;

    @Override
    public Optional<String> validar(YearMonth periodo, LocalDate hoy) {
        long borradores = asientoRepository.countByEstadoAndFechaBetween(
            EstadoAsiento.BORRADOR, periodo.atDay(1), periodo.atEndOfMonth());
        if (borradores > 0) {
            return Optional.of("Existen " + borradores + " asiento(s) en BORRADOR en el periodo "
                + PeriodoContableCerradoException.formatearPeriodo(periodo));
        }
        return Optional.empty();
    }
}
