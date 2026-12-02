package api.astro.whats_orders_manager.modules.d105.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.util.List;

/**
 * Respuesta de {@code GET /api/d105/declaraciones?anio=&trimestre=} (T-072): el estado de la declaración del trimestre, el
 * cálculo de hoy para compararlo y las acciones válidas ahora para el usuario.
 *
 * @param vigente  la última declaración no ANULADA de la cadena (la rectificativa, si hay), o null
 * @param historial todas las del trimestre, de la más antigua a la más reciente (incluye las ANULADAS)
 * @param hoy      cálculo de hoy, o null si no se pudo calcular ({@code hoyError} dice por qué)
 * @param difiere  el cálculo de hoy no coincide con lo congelado en {@code vigente} (false si no hay vigente o no hay cálculo)
 * @param saldoAFavor saldo deudor neto de los pasivos del RTS del trimestre (números positivos), o null si no hay
 * @param acciones subconjunto de CALCULAR, RECALCULAR, ANULAR, PRESENTAR, PAGAR, RECTIFICAR
 */
public record DeclaracionesRtsVistaDTO(int anio, int trimestre,
                                       @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate desde,
                                       @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate hasta,
                                       boolean puedeDeclarar, DeclaracionRtsDTO vigente, List<DeclaracionRtsDTO> historial,
                                       Hoy hoy, String hoyError, boolean difiere, SaldoAFavor saldoAFavor,
                                       List<String> acciones) {

    /** Cálculo de hoy; los montos son null si el estado es INCOMPLETO. */
    public record Hoy(String estado, String totalComputable, String cuotaIva, String renta, String cuotaTotal) {
    }

    /** {@code iva} y {@code renta} con signo (positivo = saldo deudor); {@code neto} = iva + renta, siempre mayor que cero. */
    public record SaldoAFavor(String iva, String renta, String neto) {
    }
}
