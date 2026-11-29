package api.astro.whats_orders_manager.modules.contabilidad.periodo.exception;

import java.time.YearMonth;

/**
 * Se lanza cuando una operación intenta crear, modificar, contabilizar o revertir un asiento
 * cuya fecha cae en un período contable cerrado y la política es {@code RECHAZAR} (ADR-079 §3a).
 * Traducida a HTTP 409 Conflict.
 */
public class PeriodoContableCerradoException extends IllegalStateException {

    private final YearMonth periodo;

    public PeriodoContableCerradoException(YearMonth periodo) {
        super(mensajePara(periodo));
        this.periodo = periodo;
    }

    public YearMonth getPeriodo() {
        return periodo;
    }

    public static String formatearPeriodo(YearMonth periodo) {
        return String.format("%02d-%04d", periodo.getMonthValue(), periodo.getYear());
    }

    public static String mensajePara(YearMonth periodo) {
        return "El periodo " + formatearPeriodo(periodo) + " está cerrado";
    }
}
