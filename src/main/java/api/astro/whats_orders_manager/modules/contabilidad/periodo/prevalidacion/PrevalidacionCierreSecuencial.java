package api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Cierre secuencial (ADR-079 §1b): no se puede cerrar un mes si existe un mes anterior con asientos
 * que todavía está abierto.
 */
@Component
@Order(20)
@RequiredArgsConstructor
public class PrevalidacionCierreSecuencial implements PrevalidacionCierre {

    private final AsientoContableRepository asientoRepository;
    private final PeriodoContableRepository periodoRepository;

    @Override
    public Optional<String> validar(YearMonth periodo, LocalDate hoy) {
        Optional<LocalDate> minFecha = asientoRepository.findMinFechaAsiento();
        if (minFecha.isEmpty()) {
            return Optional.empty();
        }
        YearMonth cursor = YearMonth.from(minFecha.get());
        while (cursor.isBefore(periodo)) {
            Long cantidad = asientoRepository.countByFechaBetween(cursor.atDay(1), cursor.atEndOfMonth());
            boolean tieneAsientos = cantidad != null && cantidad > 0;
            if (tieneAsientos && !periodoRepository.existsByAnioAndMesAndEstado(
                    cursor.getYear(), cursor.getMonthValue(), EstadoPeriodoContable.CERRADO)) {
                return Optional.of("No se puede cerrar "
                    + PeriodoContableCerradoException.formatearPeriodo(periodo)
                    + " porque el periodo anterior "
                    + PeriodoContableCerradoException.formatearPeriodo(cursor)
                    + " tiene asientos y sigue abierto");
            }
            cursor = cursor.plusMonths(1);
        }
        return Optional.empty();
    }
}
