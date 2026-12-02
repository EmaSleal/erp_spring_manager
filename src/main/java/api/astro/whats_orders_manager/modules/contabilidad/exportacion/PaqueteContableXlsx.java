package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.*;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.MovimientoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;
import api.astro.whats_orders_manager.modules.reportes.util.EstilosExcel;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Escribe el paquete contable como un .xlsx (T-068, ADR-082 §2). Hojas, en orden: Conciliación, Diario, Mayor, Balance de
 * comprobación, Estado de resultados, Balance General, IVA por tarifa (solo si hay meses generales) y D-105 (solo si el
 * rango termina un trimestre con declaración vigente, T-073). Los montos son
 * celdas numéricas con el formato de la moneda funcional y cada hoja termina con un pie de control.
 */
public final class PaqueteContableXlsx {

    public static final String HOJA_CONCILIACION = "Conciliación";
    public static final String HOJA_DIARIO = "Diario";
    public static final String HOJA_MAYOR = "Mayor";
    public static final String HOJA_COMPROBACION = "Balance de comprobación";
    public static final String HOJA_RESULTADOS = "Estado de resultados";
    public static final String HOJA_BALANCE = "Balance General";
    public static final String HOJA_IVA = "IVA por tarifa";
    public static final String HOJA_D105 = "D-105";

    private static final DateTimeFormatter FORMATO_FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final PaqueteContableDatos datos;
    private final LocalDateTime generado;
    private final String usuario;
    private final String version;

    private Workbook libro;
    private CellStyle titulo;
    private CellStyle encabezado;
    private CellStyle moneda;
    private CellStyle monedaNegrita;
    private CellStyle negrita;

    private PaqueteContableXlsx(PaqueteContableDatos datos, LocalDateTime generado, String usuario, String version) {
        this.datos = datos;
        this.generado = generado;
        this.usuario = usuario;
        this.version = version;
    }

    public static byte[] generar(PaqueteContableDatos datos, LocalDateTime generado, String usuario, String version) {
        return new PaqueteContableXlsx(datos, generado, usuario, version).escribir();
    }

    private byte[] escribir() {
        try (Workbook l = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            libro = l;
            titulo = EstilosExcel.titulo(l);
            encabezado = EstilosExcel.encabezado(l);
            moneda = EstilosExcel.moneda(l);
            monedaNegrita = EstilosExcel.monedaNegrita(l);
            negrita = EstilosExcel.negrita(l);
            conciliacion();
            diario();
            mayor();
            comprobacion();
            resultados();
            balance();
            if (datos.iva() != null) {
                iva();
            }
            if (datos.d105() != null) {
                d105();
            }
            l.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el paquete contable", e);
        }
    }

    // ---------------------------------------------------------------- hojas

    private void conciliacion() {
        Sheet hoja = libro.createSheet(HOJA_CONCILIACION);
        int fila = encabezadoHoja(hoja, "Conciliación del paquete contable", "Control", "Valor A", "Valor B", "Diferencia", "Estado");
        for (Control c : datos.controles()) {
            Row r = hoja.createRow(fila++);
            EstilosExcel.texto(r, 0, c.nombre());
            EstilosExcel.monto(r, 1, c.valorA(), moneda);
            EstilosExcel.monto(r, 2, c.valorB(), moneda);
            EstilosExcel.monto(r, 3, c.diferencia(), moneda);
            EstilosExcel.texto(r, 4, c.estado(), negrita);
            for (String d : c.detalle()) {
                EstilosExcel.texto(hoja.createRow(fila++), 0, "    " + d);
            }
        }
        pie(hoja, fila);
    }

    private void diario() {
        Sheet hoja = libro.createSheet(HOJA_DIARIO);
        int fila = encabezadoHoja(hoja, "Libro diario", "Fecha", "Número", "Tipo", "Concepto", "Cuenta", "Nombre", "Debe", "Haber");
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (FilaDiario d : datos.diario()) {
            Row r = hoja.createRow(fila++);
            EstilosExcel.texto(r, 0, d.fecha().toString());
            EstilosExcel.texto(r, 1, d.numero());
            EstilosExcel.texto(r, 2, d.tipo());
            EstilosExcel.texto(r, 3, d.concepto());
            EstilosExcel.texto(r, 4, d.cuentaCodigo());
            EstilosExcel.texto(r, 5, d.cuentaNombre());
            EstilosExcel.monto(r, 6, d.debe(), moneda);
            EstilosExcel.monto(r, 7, d.haber(), moneda);
            debe = debe.add(d.debe());
            haber = haber.add(d.haber());
        }
        fila = totales(hoja, fila, 5, "Total", debe, haber);
        pie(hoja, fila);
    }

    private void mayor() {
        Sheet hoja = libro.createSheet(HOJA_MAYOR);
        int fila = encabezadoHoja(hoja, "Libro mayor", "Cuenta", "Nombre", "Fecha", "Asiento", "Descripción", "Debe", "Haber", "Saldo");
        for (CuentaMayor m : datos.mayor()) {
            fila = filaMayor(hoja, fila, m.codigo(), m.nombre(), "", "", "Saldo inicial", null, null, m.saldoInicial(), negrita);
            for (MovimientoCuenta mv : m.movimientos()) {
                fila = filaMayor(hoja, fila, m.codigo(), m.nombre(), mv.getFecha().toString(), mv.getAsientoNumero(),
                    mv.getDescripcion(), mv.getDebe(), mv.getHaber(), mv.getSaldo(), null);
            }
            fila = filaMayor(hoja, fila, m.codigo(), m.nombre(), "", "", "Saldo final", m.totalDebe(), m.totalHaber(),
                m.saldoFinal(), negrita);
        }
        pie(hoja, fila);
    }

    private int filaMayor(Sheet hoja, int fila, String codigo, String nombre, String fecha, String asiento,
                          String descripcion, BigDecimal debe, BigDecimal haber, BigDecimal saldo, CellStyle estiloTexto) {
        Row r = hoja.createRow(fila);
        EstilosExcel.texto(r, 0, codigo);
        EstilosExcel.texto(r, 1, nombre);
        EstilosExcel.texto(r, 2, fecha);
        EstilosExcel.texto(r, 3, asiento);
        if (estiloTexto != null) {
            EstilosExcel.texto(r, 4, descripcion, estiloTexto);
        } else {
            EstilosExcel.texto(r, 4, descripcion);
        }
        if (debe != null) {
            EstilosExcel.monto(r, 5, debe, moneda);
        }
        if (haber != null) {
            EstilosExcel.monto(r, 6, haber, moneda);
        }
        EstilosExcel.monto(r, 7, saldo, estiloTexto != null ? monedaNegrita : moneda);
        return fila + 1;
    }

    private void comprobacion() {
        Sheet hoja = libro.createSheet(HOJA_COMPROBACION);
        int fila = encabezadoHoja(hoja, "Balance de comprobación", "Cuenta", "Nombre", "Debe", "Haber", "Saldo deudor", "Saldo acreedor");
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        BigDecimal deudor = BigDecimal.ZERO;
        BigDecimal acreedor = BigDecimal.ZERO;
        for (SaldoCuenta s : datos.comprobacion()) {
            Row r = hoja.createRow(fila++);
            EstilosExcel.texto(r, 0, s.getCuenta().getCodigo());
            EstilosExcel.texto(r, 1, s.getCuenta().getNombre());
            EstilosExcel.monto(r, 2, s.getDebe(), moneda);
            EstilosExcel.monto(r, 3, s.getHaber(), moneda);
            EstilosExcel.monto(r, 4, s.getSaldoDeudor(), moneda);
            EstilosExcel.monto(r, 5, s.getSaldoAcreedor(), moneda);
            debe = debe.add(s.getDebe());
            haber = haber.add(s.getHaber());
            deudor = deudor.add(s.getSaldoDeudor());
            acreedor = acreedor.add(s.getSaldoAcreedor());
        }
        Row t = hoja.createRow(fila++);
        EstilosExcel.texto(t, 1, "Total", negrita);
        EstilosExcel.monto(t, 2, debe, monedaNegrita);
        EstilosExcel.monto(t, 3, haber, monedaNegrita);
        EstilosExcel.monto(t, 4, deudor, monedaNegrita);
        EstilosExcel.monto(t, 5, acreedor, monedaNegrita);
        pie(hoja, fila);
    }

    @SuppressWarnings("unchecked")
    private void resultados() {
        Sheet hoja = libro.createSheet(HOJA_RESULTADOS);
        int fila = encabezadoHoja(hoja, "Estado de resultados", "Cuenta", "Nombre", "Monto");
        fila = seccion(hoja, fila, "Ingresos", (List<SaldoCuenta>) datos.resultados().get("ingresos"),
            "Total ingresos", (BigDecimal) datos.resultados().get("totalIngresos"));
        fila = seccion(hoja, fila, "Egresos", (List<SaldoCuenta>) datos.resultados().get("egresos"),
            "Total egresos", (BigDecimal) datos.resultados().get("totalEgresos"));
        fila = lineaTotal(hoja, fila, "Utilidad (pérdida) del período", (BigDecimal) datos.resultados().get("utilidad"));
        pie(hoja, fila);
    }

    @SuppressWarnings("unchecked")
    private void balance() {
        Sheet hoja = libro.createSheet(HOJA_BALANCE);
        Map<String, Object> b = datos.balance();
        int fila = encabezadoHoja(hoja, "Balance General al " + datos.hasta(), "Cuenta", "Nombre", "Monto");
        fila = seccion(hoja, fila, "Activos", (List<SaldoCuenta>) b.get("activos"), "Total activos", (BigDecimal) b.get("totalActivos"));
        fila = seccion(hoja, fila, "Pasivos", (List<SaldoCuenta>) b.get("pasivos"), "Total pasivos", (BigDecimal) b.get("totalPasivos"));
        fila = seccion(hoja, fila, "Capital", (List<SaldoCuenta>) b.get("capital"), "Total capital", (BigDecimal) b.get("totalCapital"));
        fila = lineaTotal(hoja, fila, "Resultados de ejercicios anteriores sin cerrar", (BigDecimal) b.get("resultadosAnterioresSinCerrar"));
        fila = lineaTotal(hoja, fila, "Utilidad (pérdida) del ejercicio", (BigDecimal) b.get("utilidadEjercicio"));
        fila = lineaTotal(hoja, fila, "Total pasivos + capital + resultados", (BigDecimal) b.get("totalPasivosCapital"));
        pie(hoja, fila);
    }

    private void iva() {
        Sheet hoja = libro.createSheet(HOJA_IVA);
        int fila = encabezadoHoja(hoja, "IVA por tarifa (meses en régimen general, mes completo)", "Mes", "Concepto", "Tarifa / código",
            "Tratamiento", "Base", "IVA", "IVA acreditable", "IVA no acreditable");
        for (IvaMes m : datos.iva().meses()) {
            String mes = ConciliacionContable.etiqueta(m.mes());
            for (LineaVenta v : m.ventas()) {
                fila = filaIva(hoja, fila, mes, "Ventas (débito fiscal)", v.tarifa().toPlainString() + "%", "", v.base(), v.iva(), null, null);
            }
            EstilosExcel.texto(hoja.createRow(fila++), 1,
                "Ventas: facturas con asiento de venta del mes; las notas de crédito se restan en su mes de atribución");
            for (LineaVenta v : m.notasCredito()) {
                fila = filaIva(hoja, fila, mes, "Notas de crédito (mes de atribución)", v.tarifa().toPlainString() + "%", "", v.base(), v.iva(), null, null);
            }
            for (LineaCompra c : m.compras()) {
                fila = filaIva(hoja, fila, mes, "Compras (crédito fiscal)", c.codigoTarifa(), c.tratamiento(), c.base(), c.iva(),
                    c.ivaAcreditable(), c.ivaNoAcreditable());
            }
            Row r = hoja.createRow(fila++);
            EstilosExcel.texto(r, 0, mes);
            EstilosExcel.texto(r, 1, ConciliacionContable.controlIva(m.mes()), negrita);
            EstilosExcel.monto(r, 4, m.ivaVentasRecalculado(), monedaNegrita);
            EstilosExcel.monto(r, 5, m.ivaVentasRegistrado(), monedaNegrita);
            EstilosExcel.texto(r, 6, m.ivaVentasRecalculado().compareTo(m.ivaVentasRegistrado()) == 0 ? "OK" : "DIFERENCIA", negrita);
        }
        pie(hoja, fila);
    }

    private void d105() {
        ResumenD105 d = datos.d105();
        Sheet hoja = libro.createSheet(HOJA_D105);
        int fila = encabezadoHoja(hoja, "Declaración D-105 del trimestre " + d.anio() + "-T" + d.trimestre(), "Concepto", "Valor");
        fila = filaTexto(hoja, fila, "Trimestre", d.anio() + "-T" + d.trimestre());
        fila = filaTexto(hoja, fila, "Tipo", d.tipo());
        fila = filaTexto(hoja, fila, "Estado", d.estado());
        fila = filaMonto(hoja, fila, "Cuota de IVA del RTS", d.cuotaIva());
        fila = filaMonto(hoja, fila, "Renta del RTS", d.renta());
        fila = filaMonto(hoja, fila, "Cuota total", d.cuotaTotal());
        fila = filaMonto(hoja, fila, "Total a pagar (negativo: a favor)", d.totalAPagar());
        fila = filaTexto(hoja, fila, "Número de declaración TRIBU-CR", d.numeroTribu());
        fila = filaTexto(hoja, fila, "Fecha de presentación", d.fechaPresentacion() != null ? d.fechaPresentacion().toString() : null);
        fila = filaTexto(hoja, fila, "Fecha de pago", d.fechaPago() != null ? d.fechaPago().toString() : null);
        fila = filaTexto(hoja, fila, "Asiento de la cuota", d.asientoCuota());
        fila = filaTexto(hoja, fila, "Asiento del pago", d.asientoPago());
        pie(hoja, fila);
    }

    private int filaTexto(Sheet hoja, int fila, String concepto, String valor) {
        Row r = hoja.createRow(fila);
        EstilosExcel.texto(r, 0, concepto);
        EstilosExcel.texto(r, 1, valor == null ? "" : valor);
        return fila + 1;
    }

    private int filaMonto(Sheet hoja, int fila, String concepto, BigDecimal monto) {
        Row r = hoja.createRow(fila);
        EstilosExcel.texto(r, 0, concepto);
        EstilosExcel.monto(r, 1, monto, moneda);
        return fila + 1;
    }

    private int filaIva(Sheet hoja, int fila, String mes, String concepto, String tarifa, String tratamiento, BigDecimal base,
                        BigDecimal iva, BigDecimal acreditable, BigDecimal noAcreditable) {
        Row r = hoja.createRow(fila);
        EstilosExcel.texto(r, 0, mes);
        EstilosExcel.texto(r, 1, concepto);
        EstilosExcel.texto(r, 2, tarifa);
        EstilosExcel.texto(r, 3, tratamiento);
        EstilosExcel.monto(r, 4, base, moneda);
        EstilosExcel.monto(r, 5, iva, moneda);
        if (acreditable != null) {
            EstilosExcel.monto(r, 6, acreditable, moneda);
            EstilosExcel.monto(r, 7, noAcreditable, moneda);
        }
        return fila + 1;
    }

    // ------------------------------------------------------------ utilidades

    private int seccion(Sheet hoja, int fila, String nombre, List<SaldoCuenta> cuentas, String etiquetaTotal, BigDecimal total) {
        EstilosExcel.texto(hoja.createRow(fila++), 0, nombre, negrita);
        for (SaldoCuenta s : cuentas) {
            Row r = hoja.createRow(fila++);
            EstilosExcel.texto(r, 0, s.getCuenta().getCodigo());
            EstilosExcel.texto(r, 1, s.getCuenta().getNombre());
            EstilosExcel.monto(r, 2, s.getSaldo(), moneda);
        }
        return lineaTotal(hoja, fila, etiquetaTotal, total);
    }

    private int lineaTotal(Sheet hoja, int fila, String etiqueta, BigDecimal monto) {
        Row r = hoja.createRow(fila);
        EstilosExcel.texto(r, 1, etiqueta, negrita);
        EstilosExcel.monto(r, 2, monto, monedaNegrita);
        return fila + 1;
    }

    private int totales(Sheet hoja, int fila, int columnaEtiqueta, String etiqueta, BigDecimal debe, BigDecimal haber) {
        Row r = hoja.createRow(fila);
        EstilosExcel.texto(r, columnaEtiqueta, etiqueta, negrita);
        EstilosExcel.monto(r, columnaEtiqueta + 1, debe, monedaNegrita);
        EstilosExcel.monto(r, columnaEtiqueta + 2, haber, monedaNegrita);
        return fila + 1;
    }

    /** Título y encabezados de columnas; devuelve la primera fila libre. */
    private int encabezadoHoja(Sheet hoja, String tituloHoja, String... columnas) {
        EstilosExcel.texto(hoja.createRow(0), 0, tituloHoja, titulo);
        Row r = hoja.createRow(2);
        for (int i = 0; i < columnas.length; i++) {
            EstilosExcel.texto(r, i, columnas[i], encabezado);
            hoja.setColumnWidth(i, i == 0 && columnas.length > 3 ? 4200 : 6500);
        }
        return 3;
    }

    /** Pie de control (ADR-082 §2): rango, cantidad de asientos, generación, usuario y versión. */
    private void pie(Sheet hoja, int fila) {
        int f = fila + 1;
        EstilosExcel.texto(hoja.createRow(f++), 0, "Control", negrita);
        EstilosExcel.texto(hoja.createRow(f++), 0, "Rango: " + datos.desde() + " a " + datos.hasta());
        EstilosExcel.texto(hoja.createRow(f++), 0, "Asientos contabilizados: " + datos.cantidadAsientos());
        EstilosExcel.texto(hoja.createRow(f++), 0, "Generado: " + generado.format(FORMATO_FECHA_HORA));
        EstilosExcel.texto(hoja.createRow(f++), 0, "Usuario: " + usuario);
        EstilosExcel.texto(hoja.createRow(f), 0, "Versión de la aplicación: " + version);
    }
}
