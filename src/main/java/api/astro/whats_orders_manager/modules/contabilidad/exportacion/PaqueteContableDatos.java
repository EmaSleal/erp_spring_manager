package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.MovimientoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/**
 * Datos del paquete contable de un rango (T-068, ADR-082 §2), sin ninguna dependencia de POI ni de CSV: lo calculan los
 * servicios existentes y lo escriben el XLSX y los CSV.
 *
 * @param resultados mapa de {@code generarEstadoResultados} tal cual
 * @param balance    mapa de {@code generarBalanceGeneral} (al fin del rango) tal cual
 * @param iva        null si ningún mes del rango es del régimen general
 */
public record PaqueteContableDatos(LocalDate desde, LocalDate hasta, long cantidadAsientos, List<FilaDiario> diario,
                                   List<CuentaMayor> mayor, List<SaldoCuenta> comprobacion,
                                   Map<String, Object> resultados, Map<String, Object> balance, IvaPorTarifa iva,
                                   List<Control> controles, ResumenD105 d105) {

    /** Constructor sin la hoja D-105 (rangos que no terminan un trimestre con declaración). */
    public PaqueteContableDatos(LocalDate desde, LocalDate hasta, long cantidadAsientos, List<FilaDiario> diario,
                                List<CuentaMayor> mayor, List<SaldoCuenta> comprobacion, Map<String, Object> resultados,
                                Map<String, Object> balance, IvaPorTarifa iva, List<Control> controles) {
        this(desde, hasta, cantidadAsientos, diario, mayor, comprobacion, resultados, balance, iva, controles, null);
    }

    /**
     * Resumen de la declaración D-105 vigente del trimestre (T-073). Los montos son los declarados; los asientos, sus números.
     * {@code totalAPagar} puede ser negativo (a favor). Los campos de presentación y pago son null mientras no ocurran.
     */
    public record ResumenD105(int anio, int trimestre, String tipo, String estado, BigDecimal cuotaIva, BigDecimal renta,
                              BigDecimal cuotaTotal, BigDecimal totalAPagar, String numeroTribu, LocalDate fechaPresentacion,
                              LocalDate fechaPago, String asientoCuota, String asientoPago) {
    }

    public record FilaDiario(LocalDate fecha, String numero, String tipo, String concepto, String cuentaCodigo,
                             String cuentaNombre, BigDecimal debe, BigDecimal haber) {
    }

    /** Libro mayor de una cuenta en el rango: saldo inicial (al día anterior), movimientos y saldo final. */
    public record CuentaMayor(String codigo, String nombre, BigDecimal saldoInicial, List<MovimientoCuenta> movimientos,
                              BigDecimal saldoFinal) {
        public BigDecimal totalDebe() {
            return movimientos.stream().map(MovimientoCuenta::getDebe).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public BigDecimal totalHaber() {
            return movimientos.stream().map(MovimientoCuenta::getHaber).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    /**
     * Un control de la hoja Conciliación: dos valores que deben coincidir. {@code detalle} lista las partidas que difieren
     * (p. ej. las cuentas); un control con detalle nunca es OK.
     */
    public record Control(String nombre, BigDecimal valorA, BigDecimal valorB, List<String> detalle) {
        public BigDecimal diferencia() {
            return valorA.subtract(valorB);
        }

        public boolean ok() {
            return diferencia().signum() == 0 && detalle.isEmpty();
        }

        public String estado() {
            return ok() ? "OK" : "DIFERENCIA";
        }
    }

    /** Línea del reporte de IVA: tarifa en porcentaje, base e IVA en la moneda funcional. */
    public record LineaVenta(BigDecimal tarifa, BigDecimal base, BigDecimal iva) {
    }

    public record LineaCompra(String codigoTarifa, String tratamiento, BigDecimal base, BigDecimal iva,
                              BigDecimal ivaAcreditable, BigDecimal ivaNoAcreditable) {
    }

    /**
     * IVA de un mes general. {@code ivaVentasRecalculado} e {@code ivaVentasRegistrado} son las sumas de las facturas del
     * mes recalculada con la calculadora y registrada en cada factura.
     */
    public record IvaMes(YearMonth mes, List<LineaVenta> ventas, BigDecimal ivaVentasRecalculado,
                         BigDecimal ivaVentasRegistrado, List<LineaVenta> notasCredito, List<LineaCompra> compras) {
    }

    public record IvaPorTarifa(List<IvaMes> meses) {
    }

    public PaqueteContableDatos conControles(List<Control> nuevos) {
        return new PaqueteContableDatos(desde, hasta, cantidadAsientos, diario, mayor, comprobacion, resultados,
            balance, iva, nuevos, d105);
    }

    public PaqueteContableDatos conD105(ResumenD105 resumen) {
        return new PaqueteContableDatos(desde, hasta, cantidadAsientos, diario, mayor, comprobacion, resultados,
            balance, iva, controles, resumen);
    }
}
