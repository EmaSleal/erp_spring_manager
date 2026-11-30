package api.astro.whats_orders_manager.modules.politicas;

import api.astro.whats_orders_manager.modules.regimen.enums.Regimen;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenNoDefinidoException;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenTributarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Régimen de un mes para los reportes (T-068, ADR-082 §2): el reporte de IVA por tarifa solo existe para los meses del
 * régimen general. Un mes es general si ese régimen rige en su primer día; un mes sin régimen definido no lo es.
 */
@Component
@RequiredArgsConstructor
public class PoliticaRegimenReporte {

    private final RegimenTributarioService regimenes;

    /** Meses del rango (el de {@code desde} hasta el de {@code hasta}, ambos incluidos) en régimen general, en orden. */
    public List<YearMonth> mesesGenerales(LocalDate desde, LocalDate hasta) {
        List<YearMonth> meses = new ArrayList<>();
        for (YearMonth mes = YearMonth.from(desde); !mes.isAfter(YearMonth.from(hasta)); mes = mes.plusMonths(1)) {
            if (esGeneral(mes)) {
                meses.add(mes);
            }
        }
        return meses;
    }

    private boolean esGeneral(YearMonth mes) {
        try {
            return regimenes.vigenteEn(mes.atDay(1)).getRegimen() == Regimen.GENERAL;
        } catch (RegimenNoDefinidoException e) {
            return false;
        }
    }
}
