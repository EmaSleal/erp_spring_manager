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

    /** Rango cerrado de días con el motivo por el que no cuenta (null en los días SIMPLIFICADO). */
    public record Tramo(LocalDate desde, LocalDate hasta, String motivo) {
        public long dias() {
            return java.time.temporal.ChronoUnit.DAYS.between(desde, hasta) + 1;
        }

        public boolean contiene(LocalDate dia) {
            return !dia.isBefore(desde) && !dia.isAfter(hasta);
        }
    }

    /** Los días de un rango separados en SIMPLIFICADO y excluidos (régimen general o sin régimen definido), en orden. */
    public record Intervalos(List<Tramo> simplificado, List<Tramo> excluidos) {
        public long diasExcluidos() {
            return excluidos.stream().mapToLong(Tramo::dias).sum();
        }
    }

    public static final String MOTIVO_GENERAL = "Día en régimen general";
    public static final String MOTIVO_SIN_REGIMEN = "Sin régimen definido";

    /**
     * Días de {@code [desde, hasta]} en régimen SIMPLIFICADO y los excluidos (T-070, ADR-075): los de régimen general y los
     * anteriores al primer tramo (sin régimen definido, que se excluyen y no lanzan error). Rangos cerrados y disjuntos.
     */
    public Intervalos intervalosSimplificado(LocalDate desde, LocalDate hasta) {
        List<Tramo> simplificado = new ArrayList<>();
        for (RegimenTributarioService.Intervalo i : regimenes.intervalos(Regimen.SIMPLIFICADO, desde, hasta)) {
            simplificado.add(new Tramo(i.desde(), i.hasta(), null));
        }
        List<Tramo> excluidos = new ArrayList<>();
        for (RegimenTributarioService.Intervalo i : regimenes.intervalos(Regimen.GENERAL, desde, hasta)) {
            excluidos.add(new Tramo(i.desde(), i.hasta(), MOTIVO_GENERAL));
        }
        // Lo que no es ni simplificado ni general no tiene régimen definido.
        List<Tramo> cubiertos = new ArrayList<>(simplificado);
        cubiertos.addAll(excluidos);
        cubiertos.sort(java.util.Comparator.comparing(Tramo::desde));
        LocalDate cursor = desde;
        for (Tramo t : cubiertos) {
            if (t.desde().isAfter(cursor)) {
                excluidos.add(new Tramo(cursor, t.desde().minusDays(1), MOTIVO_SIN_REGIMEN));
            }
            if (t.hasta().plusDays(1).isAfter(cursor)) {
                cursor = t.hasta().plusDays(1);
            }
        }
        if (!cursor.isAfter(hasta)) {
            excluidos.add(new Tramo(cursor, hasta, MOTIVO_SIN_REGIMEN));
        }
        excluidos.sort(java.util.Comparator.comparing(Tramo::desde));
        return new Intervalos(List.copyOf(simplificado), List.copyOf(excluidos));
    }

    private boolean esGeneral(YearMonth mes) {
        try {
            return regimenes.vigenteEn(mes.atDay(1)).getRegimen() == Regimen.GENERAL;
        } catch (RegimenNoDefinidoException e) {
            return false;
        }
    }
}
