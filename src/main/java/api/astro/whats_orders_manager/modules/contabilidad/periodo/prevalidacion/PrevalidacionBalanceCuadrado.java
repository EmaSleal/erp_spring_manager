package api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Exige que el balance de comprobación del mes esté cuadrado (Σ Debe == Σ Haber) antes de cerrar (ADR-079 §5).
 */
@Component
@Order(50)
@RequiredArgsConstructor
public class PrevalidacionBalanceCuadrado implements PrevalidacionCierre {

    private final DetalleAsientoRepository detalleRepository;

    @Override
    public Optional<String> validar(YearMonth periodo, LocalDate hoy) {
        Object[] totales = extraerFilaTotales(detalleRepository.calcularTotalesPeriodoSinCierreAnual(
            periodo.atDay(1), periodo.atEndOfMonth()));
        BigDecimal debe = aBigDecimal(totales != null && totales.length > 0 ? totales[0] : null);
        BigDecimal haber = aBigDecimal(totales != null && totales.length > 1 ? totales[1] : null);
        if (debe.compareTo(haber) != 0) {
            return Optional.of(String.format(
                "El balance de comprobación del periodo %s no cuadra (Debe: %s, Haber: %s)",
                PeriodoContableCerradoException.formatearPeriodo(periodo), debe, haber));
        }
        return Optional.empty();
    }

    /** Desempaqueta el resultado de JPQL (Hibernate puede envolver una fila de agregados en Object[][]). */
    public static Object[] extraerFilaTotales(Object[] raw) {
        if (raw == null || raw.length == 0) {
            return null;
        }
        if (raw.length == 1 && raw[0] instanceof Object[] inner) {
            return inner;
        }
        return raw;
    }

    public static BigDecimal aBigDecimal(Object valor) {
        if (valor == null) {
            return BigDecimal.ZERO;
        }
        if (valor instanceof BigDecimal bd) {
            return bd;
        }
        if (valor instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        return new BigDecimal(valor.toString());
    }
}
