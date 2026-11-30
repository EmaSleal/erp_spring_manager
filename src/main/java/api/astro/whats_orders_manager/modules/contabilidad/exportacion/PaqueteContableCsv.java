package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.*;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.MovimientoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;
import api.astro.whats_orders_manager.modules.reportes.util.CsvEscritor;

import java.util.List;
import java.util.Map;

/**
 * Un CSV por reporte del paquete contable (T-068, ADR-082 §2): UTF-8 con BOM, coma, punto decimal, sin símbolo de moneda
 * y encabezados en español. Los reportes son {@code diario, mayor, comprobacion, resultados, balance} e {@code iva}.
 */
public final class PaqueteContableCsv {

    public static final List<String> REPORTES = List.of("diario", "mayor", "comprobacion", "resultados", "balance", "iva");

    private PaqueteContableCsv() {
    }

    /** @return los bytes del CSV, o null si el reporte no es uno de {@link #REPORTES} o no hay IVA en el rango */
    public static byte[] generar(String reporte, PaqueteContableDatos datos) {
        CsvEscritor csv = new CsvEscritor();
        switch (reporte) {
            case "diario" -> diario(csv, datos);
            case "mayor" -> mayor(csv, datos);
            case "comprobacion" -> comprobacion(csv, datos);
            case "resultados" -> seccionesResultados(csv, datos);
            case "balance" -> seccionesBalance(csv, datos);
            case "iva" -> {
                if (datos.iva() == null) {
                    return null;
                }
                iva(csv, datos.iva());
            }
            default -> {
                return null;
            }
        }
        return csv.bytes();
    }

    private static void diario(CsvEscritor csv, PaqueteContableDatos d) {
        csv.fila("Fecha", "Número", "Tipo", "Concepto", "Cuenta", "Nombre", "Debe", "Haber");
        d.diario().forEach(f -> csv.fila(f.fecha(), f.numero(), f.tipo(), f.concepto(), f.cuentaCodigo(), f.cuentaNombre(),
            f.debe(), f.haber()));
    }

    private static void mayor(CsvEscritor csv, PaqueteContableDatos d) {
        csv.fila("Cuenta", "Nombre", "Fecha", "Asiento", "Descripción", "Debe", "Haber", "Saldo");
        for (CuentaMayor m : d.mayor()) {
            csv.fila(m.codigo(), m.nombre(), "", "", "Saldo inicial", "", "", m.saldoInicial());
            for (MovimientoCuenta mv : m.movimientos()) {
                csv.fila(m.codigo(), m.nombre(), mv.getFecha(), mv.getAsientoNumero(), mv.getDescripcion(), mv.getDebe(),
                    mv.getHaber(), mv.getSaldo());
            }
            csv.fila(m.codigo(), m.nombre(), "", "", "Saldo final", m.totalDebe(), m.totalHaber(), m.saldoFinal());
        }
    }

    private static void comprobacion(CsvEscritor csv, PaqueteContableDatos d) {
        csv.fila("Cuenta", "Nombre", "Debe", "Haber", "Saldo deudor", "Saldo acreedor");
        for (SaldoCuenta s : d.comprobacion()) {
            csv.fila(s.getCuenta().getCodigo(), s.getCuenta().getNombre(), s.getDebe(), s.getHaber(), s.getSaldoDeudor(),
                s.getSaldoAcreedor());
        }
    }

    @SuppressWarnings("unchecked")
    private static void seccionesResultados(CsvEscritor csv, PaqueteContableDatos d) {
        csv.fila("Sección", "Cuenta", "Nombre", "Monto");
        Map<String, Object> r = d.resultados();
        cuentas(csv, "Ingresos", (List<SaldoCuenta>) r.get("ingresos"));
        csv.fila("Ingresos", "", "Total ingresos", r.get("totalIngresos"));
        cuentas(csv, "Egresos", (List<SaldoCuenta>) r.get("egresos"));
        csv.fila("Egresos", "", "Total egresos", r.get("totalEgresos"));
        csv.fila("Resultado", "", "Utilidad (pérdida) del período", r.get("utilidad"));
    }

    @SuppressWarnings("unchecked")
    private static void seccionesBalance(CsvEscritor csv, PaqueteContableDatos d) {
        csv.fila("Sección", "Cuenta", "Nombre", "Monto");
        Map<String, Object> b = d.balance();
        cuentas(csv, "Activos", (List<SaldoCuenta>) b.get("activos"));
        csv.fila("Activos", "", "Total activos", b.get("totalActivos"));
        cuentas(csv, "Pasivos", (List<SaldoCuenta>) b.get("pasivos"));
        csv.fila("Pasivos", "", "Total pasivos", b.get("totalPasivos"));
        cuentas(csv, "Capital", (List<SaldoCuenta>) b.get("capital"));
        csv.fila("Capital", "", "Total capital", b.get("totalCapital"));
        csv.fila("Resultados", "", "Resultados de ejercicios anteriores sin cerrar", b.get("resultadosAnterioresSinCerrar"));
        csv.fila("Resultados", "", "Utilidad (pérdida) del ejercicio", b.get("utilidadEjercicio"));
        csv.fila("Total", "", "Total pasivos + capital + resultados", b.get("totalPasivosCapital"));
    }

    private static void cuentas(CsvEscritor csv, String seccion, List<SaldoCuenta> cuentas) {
        cuentas.forEach(s -> csv.fila(seccion, s.getCuenta().getCodigo(), s.getCuenta().getNombre(), s.getSaldo()));
    }

    private static void iva(CsvEscritor csv, IvaPorTarifa iva) {
        csv.fila("Mes", "Concepto", "Tarifa o código", "Tratamiento", "Base", "IVA", "IVA acreditable", "IVA no acreditable");
        for (IvaMes m : iva.meses()) {
            String mes = ConciliacionContable.etiqueta(m.mes());
            for (LineaVenta v : m.ventas()) {
                csv.fila(mes, "Ventas", v.tarifa().toPlainString(), "", v.base(), v.iva(), "", "");
            }
            for (LineaVenta v : m.notasCredito()) {
                csv.fila(mes, "Notas de crédito", v.tarifa().toPlainString(), "", v.base(), v.iva(), "", "");
            }
            for (LineaCompra c : m.compras()) {
                csv.fila(mes, "Compras", c.codigoTarifa(), c.tratamiento(), c.base(), c.iva(), c.ivaAcreditable(),
                    c.ivaNoAcreditable());
            }
            csv.fila(mes, "IVA de ventas recalculado / registrado en facturas", "", "", "", m.ivaVentasRecalculado(),
                m.ivaVentasRegistrado(), "");
        }
    }
}
