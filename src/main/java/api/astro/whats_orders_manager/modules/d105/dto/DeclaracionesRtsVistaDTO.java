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
 * @param avisoRecalcular T-073: texto si la vigente está CALCULADA y el tramo de parámetros de hoy en el último día del
 *                        trimestre ya no es el que se congeló; null si no
 * @param cambios  T-073: líneas nuevas, anuladas o cambiadas desde la presentación (vigente PRESENTADA o PAGADA), o null
 * @param diferenciaCambios T-073: cálculo de hoy menos lo declarado, por impuesto; null si no hay {@code cambios} o el cálculo está incompleto
 * @param borradoresPendientes T-073: borradores de compra pendientes en el trimestre
 */
public record DeclaracionesRtsVistaDTO(int anio, int trimestre,
                                       @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate desde,
                                       @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate hasta,
                                       boolean puedeDeclarar, DeclaracionRtsDTO vigente, List<DeclaracionRtsDTO> historial,
                                       Hoy hoy, String hoyError, boolean difiere, SaldoAFavor saldoAFavor,
                                       List<String> acciones, String avisoRecalcular, List<Cambio> cambios,
                                       DiferenciaCambios diferenciaCambios, long borradoresPendientes) {

    public DeclaracionesRtsVistaDTO(int anio, int trimestre, LocalDate desde, LocalDate hasta, boolean puedeDeclarar,
                                    DeclaracionRtsDTO vigente, List<DeclaracionRtsDTO> historial, Hoy hoy, String hoyError,
                                    boolean difiere, SaldoAFavor saldoAFavor, List<String> acciones) {
        this(anio, trimestre, desde, hasta, puedeDeclarar, vigente, historial, hoy, hoyError, difiere, saldoAFavor, acciones,
            null, null, null, 0);
    }

    /**
     * Una línea de CxP distinta de lo declarado. {@code tipo}: NUEVA (hoy entra y no estaba), ANULADA (estaba y hoy no entra,
     * por CxP anulada o línea que ya no cumple) o CAMBIADA (monto computable o categoría distintos). Montos como en
     * {@link DeclaracionRtsDTO}; las categorías son el nombre del enum o null.
     */
    public record Cambio(String tipo, Long cxpId, Long cxpLineaId, String numeroCxp,
                         @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate fechaComprobante, String categoriaAntes,
                         String categoriaHoy, String computableAntes, String computableHoy) {
    }

    /** Cálculo de hoy menos lo declarado en la vigente, por impuesto (lo que llevaría una rectificativa). */
    public record DiferenciaCambios(String iva, String renta) {
    }

    /** Cálculo de hoy; los montos son null si el estado es INCOMPLETO. */
    public record Hoy(String estado, String totalComputable, String cuotaIva, String renta, String cuotaTotal) {
    }

    /** {@code iva} y {@code renta} con signo (positivo = saldo deudor); {@code neto} = iva + renta, siempre mayor que cero. */
    public record SaldoAFavor(String iva, String renta, String neto) {
    }
}
