package api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.repository.NotaFacturaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Impide cerrar un mes mientras existan notas de crédito EN_TRAMITE con fecha contable en ese período
 * (ADR-079 §3c y §5).
 */
@Component
@Order(40)
@RequiredArgsConstructor
public class PrevalidacionSinNotasEnTramite implements PrevalidacionCierre {

    private final NotaFacturaRepository notaFacturaRepository;

    @Override
    public Optional<String> validar(YearMonth periodo, LocalDate hoy) {
        long enTramite = notaFacturaRepository.countByEstadoAndFechaContableBetween(
            EstadoNotaFactura.EN_TRAMITE, periodo.atDay(1), periodo.atEndOfMonth());
        if (enTramite > 0) {
            return Optional.of("Existen " + enTramite + " nota(s) de crédito EN_TRAMITE con fecha contable en "
                + PeriodoContableCerradoException.formatearPeriodo(periodo));
        }
        return Optional.empty();
    }
}
