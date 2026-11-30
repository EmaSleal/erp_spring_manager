package api.astro.whats_orders_manager.modules.integraciones.gastos.contrato;

import api.astro.whats_orders_manager.modules.compras.model.MotivoBorradorCompra;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Revalidación propia del ERP (contrato gastos_entradas v1 §4.2-4.3; T-071 criterio 7): no usa ninguna marca de
 * {@code lectura}. Devuelve los motivos que se deciden solo con los datos; PROVEEDOR_NO_ENCONTRADO y PERIODO_CERRADO los agrega
 * el servicio, que consulta proveedores y períodos.
 *
 * <p>Sumas: {@code subtotal − descuento + iva = total} y, si hay líneas, Σ base = subtotal − descuento, Σ iva = iva y
 * Σ total = total, todas con tolerancia de ±0,05 (el {@code base} de cada línea es la base imponible, ya neta del descuento).
 */
public final class RevalidadorCompraGastos {

    public static final BigDecimal TOLERANCIA = new BigDecimal("0.05");
    private static final DateTimeFormatter FECHA_CLAVE = DateTimeFormatter.ofPattern("ddMMyy");

    private RevalidadorCompraGastos() {
    }

    public static Set<MotivoBorradorCompra> motivos(SolicitudCompraGastos s) {
        Set<MotivoBorradorCompra> m = EnumSet.noneOf(MotivoBorradorCompra.class);
        if (s.identificacion() == null) {
            m.add(MotivoBorradorCompra.SIN_IDENTIFICACION);
        }
        if (s.fecha() == null) {
            m.add(MotivoBorradorCompra.SIN_FECHA);
        }
        if (s.clave() == null && s.consecutivo() == null) {
            m.add(MotivoBorradorCompra.SIN_COMPROBANTE);
        }
        if (s.lineas().isEmpty()) {
            m.add(MotivoBorradorCompra.SIN_LINEAS);
        } else if (s.lineas().stream().anyMatch(l -> l.tarifaCodigo() == null)) {
            m.add(MotivoBorradorCompra.LINEA_SIN_TARIFA);
        }
        if (!sumasCuadran(s)) {
            m.add(MotivoBorradorCompra.SUMA_NO_CUADRA);
        }
        if (!claveCoincide(s)) {
            m.add(MotivoBorradorCompra.CLAVE_NO_COINCIDE);
        }
        return m;
    }

    static boolean sumasCuadran(SolicitudCompraGastos s) {
        BigDecimal neto = s.subtotal().subtract(s.descuento());
        if (!cerca(neto.add(s.iva()), s.total())) {
            return false;
        }
        if (s.lineas().isEmpty()) {
            return true;
        }
        BigDecimal base = BigDecimal.ZERO;
        BigDecimal iva = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
        for (SolicitudCompraGastos.Linea l : s.lineas()) {
            base = base.add(l.base());
            iva = iva.add(l.iva());
            total = total.add(l.total());
        }
        return cerca(base, neto) && cerca(iva, s.iva()) && cerca(total, s.total());
    }

    /**
     * Con clave e identificación, la cédula de la clave (posiciones 10–21, sin ceros de relleno) debe ser la identificación; con
     * clave y fecha, la fecha de la clave (posiciones 4–9, DDMMAA) debe ser la fecha. Sin clave no hay nada que comparar.
     */
    static boolean claveCoincide(SolicitudCompraGastos s) {
        String clave = s.clave();
        if (clave == null) {
            return true;
        }
        if (s.identificacion() != null && !Objects.equals(cedulaDeClave(clave), s.identificacion())) {
            return false;
        }
        return s.fecha() == null || clave.substring(3, 9).equals(s.fecha().format(FECHA_CLAVE));
    }

    /** Cédula del emisor en la clave: posiciones 10–21 sin ceros a la izquierda. */
    public static String cedulaDeClave(String clave) {
        String c = clave.substring(9, 21).replaceFirst("^0+", "");
        return c.isEmpty() ? "0" : c;
    }

    /** Consecutivo del comprobante dentro de la clave: posiciones 22–41. */
    public static String consecutivoDeClave(String clave) {
        return clave.substring(21, 41);
    }

    private static boolean cerca(BigDecimal a, BigDecimal b) {
        return a.subtract(b).abs().compareTo(TOLERANCIA) <= 0;
    }
}
