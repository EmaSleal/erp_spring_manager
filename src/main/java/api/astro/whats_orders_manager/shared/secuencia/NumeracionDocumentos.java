package api.astro.whats_orders_manager.shared.secuencia;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Números de documento sobre {@link SecuenciaService} (ADR-081). Cada documento conserva su formato; solo cambió el
 * mecanismo (antes máximo + 1 con {@code synchronized}).
 *
 * <ul>
 *   <li>Asiento: {@code ASI-AAAA-####}, con el año de la fecha del asiento (ADR-081 §3a).</li>
 *   <li>Cuenta por pagar: {@code CPP-AAAA-#####}.</li>
 *   <li>Pago a proveedor: {@code PP-AAAA-#####}.</li>
 *   <li>Orden de compra: {@code OC-AAAA-#####}.</li>
 *   <li>Pago de cliente: {@code PAG-AAAAMMDD-####}. Su consecutivo vuelve a 1 cada día, así que la secuencia es por día:
 *       tipo {@code PAG-AAAAMMDD} y el año de esa fecha.</li>
 * </ul>
 * Las filas sembradas por la migración V66 usan los mismos tipos.
 */
@Component
public class NumeracionDocumentos {

    public static final String TIPO_ASIENTO = "ASI";
    public static final String TIPO_CUENTA_POR_PAGAR = "CPP";
    public static final String TIPO_PAGO_PROVEEDOR = "PP";
    public static final String TIPO_ORDEN_COMPRA = "OC";
    public static final String PREFIJO_PAGO_CLIENTE = "PAG-";
    /** Secuencia interna de facturas (T-077, ADR-092/093): continua, sin reinicio anual ({@link #ANIO_CONTINUO}). */
    public static final String TIPO_FACTURA_INTERNA = "FAC";
    public static final int ANIO_CONTINUO = 0;

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final SecuenciaService secuencias;

    public NumeracionDocumentos(SecuenciaService secuencias) {
        this.secuencias = secuencias;
    }

    /** Numeración con secuencias en memoria, para pruebas unitarias sin base de datos. */
    public static NumeracionDocumentos enMemoria() {
        return new NumeracionDocumentos(SecuenciaService.enMemoria());
    }

    public String asiento(LocalDate fecha) {
        int anio = fecha.getYear();
        return String.format("%s-%d-%04d", TIPO_ASIENTO, anio, secuencias.siguiente(TIPO_ASIENTO, anio));
    }

    public String cuentaPorPagar(LocalDate hoy) {
        return conAnio(TIPO_CUENTA_POR_PAGAR, hoy.getYear());
    }

    public String pagoProveedor(LocalDate hoy) {
        return conAnio(TIPO_PAGO_PROVEEDOR, hoy.getYear());
    }

    public String ordenCompra(LocalDate hoy) {
        return conAnio(TIPO_ORDEN_COMPRA, hoy.getYear());
    }

    public String pagoCliente(LocalDate fecha) {
        String prefijoDia = PREFIJO_PAGO_CLIENTE + fecha.format(DIA);
        return String.format("%s-%04d", prefijoDia, secuencias.siguiente(prefijoDia, fecha.getYear()));
    }

    private String conAnio(String tipo, int anio) {
        return String.format("%s-%d-%05d", tipo, anio, secuencias.siguiente(tipo, anio));
    }
}
