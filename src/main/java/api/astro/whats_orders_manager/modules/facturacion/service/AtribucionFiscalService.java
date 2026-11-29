package api.astro.whats_orders_manager.modules.facturacion.service;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.facturacion.enums.CodigoReferenciaNota;
import api.astro.whats_orders_manager.modules.facturacion.enums.PeriodoAtribucion;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Regla única de la fecha contable y del período fiscal de atribución de una nota de crédito o débito o de una factura
 * sustituta (ADR-050, que reemplaza el §4 de ADR-037 y de ADR-045).
 *
 * <ul>
 *   <li>Fecha contable: la fecha del documento para todos los códigos ({@link #fechaContable}).</li>
 *   <li>Período fiscal de atribución (mes del IVA): por defecto el de {@link CodigoReferenciaNota#getPeriodoAtribucion()}
 *       (01, 02, 06, 12 y 07 → emisión; 13, 14 y 15 → factura original). Cada código con regla es configurable con
 *       {@code facturacion.notas.atribucion.codigo-NN} = ORIGINAL | EMISION.</li>
 * </ul>
 *
 * El período se calcula al crear el documento y se guarda: cambiar la propiedad no toca los documentos ya creados.
 */
@Service
public class AtribucionFiscalService {

    public static final String PREFIJO_PROPIEDAD = "facturacion.notas.atribucion.codigo-";
    public static final String PROPIEDAD_CODIGO_15 = PREFIJO_PROPIEDAD + "15";
    private static final DateTimeFormatter PERIODO = DateTimeFormatter.ofPattern("yyyy-MM");

    /** Atribución configurada por código; los códigos sin propiedad usan el valor por defecto del código. */
    private final Map<CodigoReferenciaNota, PeriodoAtribucion> configuradas = new EnumMap<>(CodigoReferenciaNota.class);
    private final ValidadorPeriodoAsiento validadorPeriodo;

    /** Lee {@code facturacion.notas.atribucion.codigo-NN} de cada código con regla; si falta, rige el valor por defecto. */
    @Autowired
    public AtribucionFiscalService(Environment env,
                                   @Nullable ValidadorPeriodoAsiento validadorPeriodo) {
        this.validadorPeriodo = validadorPeriodo != null ? validadorPeriodo : ValidadorPeriodoAsiento.sinCierres();
        for (CodigoReferenciaNota c : CodigoReferenciaNota.values()) {
            if (c.getPeriodoAtribucion() != null) {
                String valor = env.getProperty(PREFIJO_PROPIEDAD + c.getCodigo());
                if (valor != null) {
                    configuradas.put(c, parsear(PREFIJO_PROPIEDAD + c.getCodigo(), valor));
                }
            }
        }
    }

    /** Constructor para pruebas sin cierre de períodos. */
    public AtribucionFiscalService(Environment env) {
        this(env, ValidadorPeriodoAsiento.sinCierres());
    }

    /** Solo el código 15 configurado (atajo para pruebas). */
    public AtribucionFiscalService(String atribucionCodigo15) {
        this(atribucionCodigo15, ValidadorPeriodoAsiento.sinCierres());
    }

    /** Solo el código 15 configurado con validador de períodos explícito (atajo para pruebas). */
    public AtribucionFiscalService(String atribucionCodigo15, ValidadorPeriodoAsiento validadorPeriodo) {
        this.validadorPeriodo = validadorPeriodo != null ? validadorPeriodo : ValidadorPeriodoAsiento.sinCierres();
        configuradas.put(CodigoReferenciaNota.SUSTITUYE_COMPROBANTE_ERROR_MATERIAL,
            parsear(PROPIEDAD_CODIGO_15, atribucionCodigo15));
    }

    private static PeriodoAtribucion parsear(String propiedad, String valor) {
        try {
            return PeriodoAtribucion.valueOf(valor == null ? "" : valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Valor inválido «" + valor + "» en " + propiedad
                + ": se esperaba ORIGINAL o EMISION");
        }
    }

    /**
     * Único punto de la fecha contable (ADR-050 §1, ADR-079 §3b): si el mes del documento está abierto, devuelve
     * {@code fechaDocumento}; si está cerrado, la corre al día 1 del primer período abierto.
     */
    public LocalDate fechaContable(LocalDate fechaDocumento) {
        if (fechaDocumento == null) {
            throw new IllegalArgumentException("La fecha del documento es obligatoria");
        }
        return validadorPeriodo.primerDiaAbiertoDesde(fechaDocumento);
    }

    /** Atribución que rige para un código: la configurada o, si no hay propiedad, el valor por defecto del código. */
    public PeriodoAtribucion atribucionDe(CodigoReferenciaNota codigo) {
        PeriodoAtribucion configurada = configuradas.get(codigo);
        if (configurada != null) {
            return configurada;
        }
        PeriodoAtribucion atribucion = codigo.getPeriodoAtribucion();
        if (atribucion == null) {
            throw new IllegalStateException("El código de referencia " + codigo.getCodigo()
                + " no define el período fiscal de atribución");
        }
        return atribucion;
    }

    /**
     * Mes al que se atribuye el IVA del documento.
     *
     * @param fechaEmisionDocumento    fecha de emisión de la nota o de la sustituta
     * @param fechaEmisionOriginalAceptada fecha de emisión del comprobante ACEPTADO de la factura original
     */
    public YearMonth periodo(CodigoReferenciaNota codigo, LocalDate fechaEmisionDocumento,
                             LocalDateTime fechaEmisionOriginalAceptada) {
        if (atribucionDe(codigo) == PeriodoAtribucion.ORIGINAL) {
            if (fechaEmisionOriginalAceptada == null) {
                throw new IllegalStateException("El código " + codigo.getCodigo() + " se atribuye al mes de la factura "
                    + "original y su comprobante aceptado no tiene fecha de emisión");
            }
            return YearMonth.from(fechaEmisionOriginalAceptada);
        }
        if (fechaEmisionDocumento == null) {
            throw new IllegalArgumentException("La fecha de emisión del documento es obligatoria");
        }
        return YearMonth.from(fechaEmisionDocumento);
    }

    /** {@link #periodo} en el formato guardado, AAAA-MM. */
    public String periodoTexto(CodigoReferenciaNota codigo, LocalDate fechaEmisionDocumento,
                               LocalDateTime fechaEmisionOriginalAceptada) {
        return PERIODO.format(periodo(codigo, fechaEmisionDocumento, fechaEmisionOriginalAceptada));
    }

    /** Formato AAAA-MM de un mes. */
    public static String formatear(YearMonth mes) {
        return PERIODO.format(mes);
    }

    /** Una factura sustituta sin fecha contable o sin período de atribución no se guarda ni se contabiliza. */
    public static void exigirAtribucion(Factura sustituta) {
        if (sustituta.getFacturaSustituida() == null) {
            return;
        }
        if (sustituta.getFechaContable() == null || sustituta.getPeriodoFiscalAtribucion() == null
            || sustituta.getPeriodoFiscalAtribucion().isBlank()) {
            throw new IllegalStateException("La factura sustituta " + sustituta.getNumeroFactura()
                + " debe tener fecha contable y período fiscal de atribución");
        }
    }
}
