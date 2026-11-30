package api.astro.whats_orders_manager.modules.d105.service;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Rango que se consulta del D-105 (T-070): un trimestre calendario o un mes. Sin parámetros, el trimestre de «hoy»
 * (hoy lo da el reloj de la aplicación, nunca la fecha del sistema).
 */
public record D105Periodo(Modo modo, int anio, int trimestre, int mes, LocalDate desde, LocalDate hasta) {

    public enum Modo { TRIMESTRAL, MENSUAL }

    public static D105Periodo resolver(String modo, Integer anio, Integer trimestre, Integer mes, LocalDate hoy) {
        Modo m;
        if (modo == null || modo.isBlank() || "trimestral".equalsIgnoreCase(modo.trim())) {
            m = Modo.TRIMESTRAL;
        } else if ("mensual".equalsIgnoreCase(modo.trim())) {
            m = Modo.MENSUAL;
        } else {
            throw new IllegalArgumentException("El modo debe ser trimestral o mensual");
        }
        int a = anio != null ? anio : hoy.getYear();
        if (a < 2000 || a > 2100) {
            throw new IllegalArgumentException("El año debe estar entre 2000 y 2100");
        }
        if (m == Modo.MENSUAL) {
            int mm = mes != null ? mes : hoy.getMonthValue();
            if (mm < 1 || mm > 12) {
                throw new IllegalArgumentException("El mes debe estar entre 1 y 12");
            }
            YearMonth ym = YearMonth.of(a, mm);
            return new D105Periodo(m, a, (mm - 1) / 3 + 1, mm, ym.atDay(1), ym.atEndOfMonth());
        }
        int t = trimestre != null ? trimestre : (hoy.getMonthValue() - 1) / 3 + 1;
        if (t < 1 || t > 4) {
            throw new IllegalArgumentException("El trimestre debe estar entre 1 y 4");
        }
        int primerMes = (t - 1) * 3 + 1;
        return new D105Periodo(m, a, t, primerMes, LocalDate.of(a, primerMes, 1),
            YearMonth.of(a, primerMes + 2).atEndOfMonth());
    }

    public boolean mensual() {
        return modo == Modo.MENSUAL;
    }

    /** Parámetros de la URL que reproducen este período (para los enlaces de exportación). */
    public String query() {
        return mensual() ? "modo=mensual&anio=" + anio + "&mes=" + mes : "modo=trimestral&anio=" + anio + "&trimestre=" + trimestre;
    }

    /** Rótulo del período, p. ej. «2027-T1» o «2027-02». */
    public String etiqueta() {
        return mensual() ? String.format("%d-%02d", anio, mes) : anio + "-T" + trimestre;
    }
}
