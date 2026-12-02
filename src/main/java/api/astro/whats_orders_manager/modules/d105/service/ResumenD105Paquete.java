package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.ResumenD105;
import api.astro.whats_orders_manager.modules.contabilidad.exportacion.ProveedorResumenD105;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionRtsDTO;
import api.astro.whats_orders_manager.modules.d105.model.DeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.EstadoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.repository.DeclaracionRtsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

/** Resumen de la declaración vigente del trimestre para la hoja «D-105» del paquete contable (T-073, criterio 8). */
@Component
@RequiredArgsConstructor
public class ResumenD105Paquete implements ProveedorResumenD105 {

    private final DeclaracionRtsRepository declaraciones;

    @Override
    @Transactional(readOnly = true)
    public Optional<ResumenD105> resumenDelUltimoMes(LocalDate desde, LocalDate hasta) {
        YearMonth ultimo = YearMonth.from(hasta);
        if (ultimo.getMonthValue() % 3 != 0) {
            return Optional.empty();
        }
        int trimestre = ultimo.getMonthValue() / 3;
        DeclaracionRts vigente = null;
        for (DeclaracionRts d : declaraciones.findByAnioAndTrimestreOrderByIdAsc(ultimo.getYear(), trimestre)) {
            if (d.getEstado() != EstadoDeclaracionRts.ANULADA) {
                vigente = d;
            }
        }
        if (vigente == null) {
            return Optional.empty();
        }
        return Optional.of(new ResumenD105(vigente.getAnio(), vigente.getTrimestre(), vigente.getTipo().name(),
            vigente.getEstado().name(), vigente.getCuotaIva(), vigente.getRenta(), vigente.getCuotaTotal(),
            DeclaracionRtsDTO.totalAPagar(vigente), vigente.getNumeroTribu(), vigente.getFechaPresentacion(),
            vigente.getFechaPago(), vigente.getAsientoCuota() != null ? vigente.getAsientoCuota().getNumero() : null,
            vigente.getAsientoPago() != null ? vigente.getAsientoPago().getNumero() : null));
    }
}
