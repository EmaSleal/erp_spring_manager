package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionOmitible;
import api.astro.whats_orders_manager.modules.d105.model.EstadoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.TipoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.repository.DeclaracionRtsRepository;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;
import java.util.Set;

/**
 * Bloquea el cierre de marzo, junio, setiembre y diciembre mientras el trimestre, si tuvo días SIMPLIFICADO, no tenga una
 * declaración ORIGINAL en CALCULADA, PRESENTADA o PAGADA (T-073, ADR-087 §5, docs/diseno/DECLARACION_D105.md §3).
 *
 * Coexistencia con el régimen general: si el trimestre no tuvo días SIMPLIFICADO (o no hay régimen definido), no bloquea.
 * Eso lo decide {@link PoliticaRegimenReporte}; esta clase nunca consulta el régimen directamente. Es
 * {@link PrevalidacionOmitible}: un usuario con permiso propio puede cerrar sin D-105 con motivo auditado.
 */
@Component
@Order(60)
@RequiredArgsConstructor
public class PrevalidacionD105Declarado implements PrevalidacionOmitible {

    public static final String MENSAJE = "Calcule y contabilice el D-105 del trimestre antes de cerrar";

    private static final Set<EstadoDeclaracionRts> ESTADOS_VALIDOS =
        Set.of(EstadoDeclaracionRts.CALCULADA, EstadoDeclaracionRts.PRESENTADA, EstadoDeclaracionRts.PAGADA);

    private final PoliticaRegimenReporte politica;
    private final DeclaracionRtsRepository declaraciones;

    @Override
    public Optional<String> validar(YearMonth periodo, LocalDate hoy) {
        if (periodo.getMonthValue() % 3 != 0) {
            return Optional.empty();
        }
        LocalDate desde = periodo.minusMonths(2).atDay(1);
        LocalDate hasta = periodo.atEndOfMonth();
        if (politica.intervalosSimplificado(desde, hasta).simplificado().isEmpty()) {
            return Optional.empty();
        }
        int trimestre = periodo.getMonthValue() / 3;
        if (declaraciones.existsByAnioAndTrimestreAndTipoAndEstadoIn(periodo.getYear(), trimestre, TipoDeclaracionRts.ORIGINAL,
            ESTADOS_VALIDOS)) {
            return Optional.empty();
        }
        return Optional.of(MENSAJE);
    }
}
