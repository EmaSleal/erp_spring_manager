package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Aviso;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.Linea;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado.ResumenCategoria;
import api.astro.whats_orders_manager.modules.reportes.util.EstilosExcel;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Exportación del D-105 a Excel (hojas «Resumen» y «Detalle»), CSV (columnas fijas) y PDF (T-070, criterios 15 y 19).
 * Vive en el módulo del D-105, aparte de ExportServiceImpl; reutiliza los estilos públicos de {@link EstilosExcel}.
 * Cuando el resultado está INCOMPLETO no se exporta ninguna cuota: solo los subtotales y el motivo.
 */
@Service
public class D105ExportService {

    public static final String HOJA_RESUMEN = "Resumen";
    public static final String HOJA_DETALLE = "Detalle";

    /** Tipos de registro de la primera columna del CSV. */
    public static final String TIPO_RESUMEN = "RESUMEN";
    public static final String TIPO_TOTAL = "TOTAL";
    public static final String TIPO_DETALLE = "DETALLE";

    /** Nombres de los totales del CSV (columna CATEGORIA de los registros TOTAL). */
    public static final String TOTAL_COMPUTABLE = "TOTAL_COMPUTABLE";
    public static final String TOTAL_CUOTA_IVA = "CUOTA_IVA";
    public static final String TOTAL_RENTA = "RENTA";
    public static final String TOTAL_CUOTA = "CUOTA_TOTAL";
    public static final String TOTAL_CUOTA_REDONDEADA = "CUOTA_REDONDEADA";

    /**
     * Columnas fijas del CSV, en este orden. RESUMEN: CATEGORIA, LINEAS, BASE_CRC, IVA_CRC, MONTO_COMPUTABLE_CRC, FACTOR,
     * CUOTA. TOTAL: CATEGORIA (nombre del total) y CUOTA (valor; vacío si INCOMPLETO). DETALLE: el resto de columnas.
     */
    public static final List<String> COLUMNAS_CSV = List.of("TIPO", "FECHA_COMPROBANTE", "CXP", "CEDULA_PROVEEDOR",
        "PROVEEDOR", "REGIMEN_PROVEEDOR", "NUMERO_COMPROBANTE", "CLAVE_COMPROBANTE", "CUENTA", "TARIFA", "MONEDA",
        "TIPO_CAMBIO", "BASE", "IVA", "BASE_CRC", "IVA_CRC", "TOTAL_CRC", "MONTO_COMPUTABLE_CRC", "CATEGORIA", "LINEAS",
        "FACTOR", "CUOTA", "INCLUIDA", "MOTIVO");

    private static final List<String> COLUMNAS_DETALLE = List.of("Fecha comprobante", "CxP", "Cédula proveedor", "Proveedor",
        "Régimen proveedor", "N.º comprobante", "Clave", "Cuenta", "Tarifa", "Moneda", "Tipo de cambio", "Base", "IVA",
        "Total CRC", "Monto computable CRC", "Categoría", "Incluida", "Motivo");

    public static final String MENSAJE_INCOMPLETO = "INCOMPLETO: no se muestra la cuota";

    public byte[] excel(D105Resultado r) {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle titulo = EstilosExcel.titulo(libro);
            CellStyle encabezado = EstilosExcel.encabezado(libro);
            CellStyle moneda = EstilosExcel.moneda(libro);
            CellStyle monedaNegrita = EstilosExcel.monedaNegrita(libro);
            CellStyle negrita = EstilosExcel.negrita(libro);
            CellStyle factor = libro.createCellStyle();
            factor.setDataFormat(libro.createDataFormat().getFormat("0.000000"));

            Sheet resumen = libro.createSheet(HOJA_RESUMEN);
            int fila = 0;
            EstilosExcel.texto(resumen.createRow(fila++), 0, "D-105 " + rango(r), titulo);
            EstilosExcel.texto(resumen.createRow(fila++), 0, "Estado: " + r.estado());
            EstilosExcel.texto(resumen.createRow(fila++), 0, "Tramo de parámetros desde " + r.tramo().vigenteDesde()
                + (r.tramo().nota() == null || r.tramo().nota().isBlank() ? "" : " — " + r.tramo().nota()));
            EstilosExcel.texto(resumen.createRow(fila++), 0, "Días excluidos por régimen: " + r.diasExcluidos());
            EstilosExcel.texto(resumen.createRow(fila++), 0, "Base: " + (r.tramo().baseConIva() ? "con IVA" : "sin IVA"));
            fila++;
            Row cab = resumen.createRow(fila++);
            String[] titulos = {"Categoría", "Líneas", "Base CRC", "IVA CRC", "Monto computable CRC", "Factor", "Cuota"};
            for (int i = 0; i < titulos.length; i++) {
                EstilosExcel.texto(cab, i, titulos[i], encabezado);
            }
            for (ResumenCategoria c : r.resumen()) {
                Row f = resumen.createRow(fila++);
                EstilosExcel.texto(f, 0, c.categoria().getEtiqueta());
                f.createCell(1).setCellValue(c.lineas());
                EstilosExcel.monto(f, 2, c.baseCrc(), moneda);
                EstilosExcel.monto(f, 3, c.ivaCrc(), moneda);
                EstilosExcel.monto(f, 4, c.montoComputable(), moneda);
                f.createCell(5).setCellValue(c.factor().doubleValue());
                f.getCell(5).setCellStyle(factor);
                EstilosExcel.monto(f, 6, c.cuota(), moneda);
            }
            fila++;
            if (r.estado() == D105Resultado.Estado.INCOMPLETO) {
                EstilosExcel.texto(resumen.createRow(fila++), 0, MENSAJE_INCOMPLETO, negrita);
            } else {
                fila = totalExcel(resumen, fila, "Total computable", r.totalComputable(), moneda, negrita);
                fila = totalExcel(resumen, fila, "Cuota de IVA", r.cuotaIva(), moneda, negrita);
                fila = totalExcel(resumen, fila, "Renta", r.renta(), moneda, negrita);
                fila = totalExcel(resumen, fila, "Cuota total", r.cuotaTotal(), moneda, negrita);
                fila = totalExcel(resumen, fila, "Cuota total redondeada", r.cuotaRedondeada(), monedaNegrita, negrita);
            }
            fila++;
            EstilosExcel.texto(resumen.createRow(fila++), 0, "Avisos", negrita);
            for (Aviso a : r.avisos()) {
                EstilosExcel.texto(resumen.createRow(fila++), 0, a.mensaje());
            }
            for (int i = 0; i < titulos.length; i++) {
                resumen.autoSizeColumn(i);
            }

            Sheet detalle = libro.createSheet(HOJA_DETALLE);
            Row cabD = detalle.createRow(0);
            for (int i = 0; i < COLUMNAS_DETALLE.size(); i++) {
                EstilosExcel.texto(cabD, i, COLUMNAS_DETALLE.get(i), encabezado);
            }
            int n = 1;
            for (Linea l : r.lineas()) {
                Row f = detalle.createRow(n++);
                EstilosExcel.texto(f, 0, str(l.fechaComprobante()));
                EstilosExcel.texto(f, 1, l.cxpNumero());
                EstilosExcel.texto(f, 2, l.proveedorCedula());
                EstilosExcel.texto(f, 3, l.proveedorNombre());
                EstilosExcel.texto(f, 4, l.regimenProveedor());
                EstilosExcel.texto(f, 5, l.numeroComprobante());
                EstilosExcel.texto(f, 6, l.claveComprobante());
                EstilosExcel.texto(f, 7, l.cuentaCodigo());
                EstilosExcel.texto(f, 8, l.codigoTarifa());
                EstilosExcel.texto(f, 9, str(l.moneda()));
                if (l.tipoCambio() != null) {
                    f.createCell(10).setCellValue(l.tipoCambio().doubleValue());
                }
                EstilosExcel.monto(f, 11, l.base(), moneda);
                EstilosExcel.monto(f, 12, l.iva(), moneda);
                if (l.totalCrc() != null) {
                    EstilosExcel.monto(f, 13, l.totalCrc(), moneda);
                }
                if (computable(l) != null) {
                    EstilosExcel.monto(f, 14, computable(l), moneda);
                }
                EstilosExcel.texto(f, 15, l.categoria() == null ? "" : l.categoria().getEtiqueta());
                EstilosExcel.texto(f, 16, l.incluida() ? "Sí" : "No");
                EstilosExcel.texto(f, 17, l.motivo());
            }
            for (int i = 0; i < COLUMNAS_DETALLE.size(); i++) {
                detalle.autoSizeColumn(i);
            }
            libro.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el Excel del D-105: " + e.getMessage(), e);
        }
    }

    private static int totalExcel(Sheet hoja, int fila, String rotulo, BigDecimal valor, CellStyle moneda, CellStyle negrita) {
        Row f = hoja.createRow(fila);
        EstilosExcel.texto(f, 0, rotulo, negrita);
        EstilosExcel.monto(f, 4, valor, moneda);
        return fila + 1;
    }

    public byte[] csv(D105Resultado r) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", COLUMNAS_CSV)).append("\r\n");
        for (ResumenCategoria c : r.resumen()) {
            sb.append(fila(TIPO_RESUMEN, "", "", "", "", "", "", "", "", "", "", "", "", "", dec(c.baseCrc()), dec(c.ivaCrc()),
                "", dec(c.montoComputable()), c.categoria().name(), String.valueOf(c.lineas()), plano(c.factor()),
                dec(c.cuota()), "", ""));
        }
        boolean completo = r.estado() == D105Resultado.Estado.COMPLETO;
        total(sb, TOTAL_COMPUTABLE, r.totalComputable(), completo);
        total(sb, TOTAL_CUOTA_IVA, r.cuotaIva(), completo);
        total(sb, TOTAL_RENTA, r.renta(), completo);
        total(sb, TOTAL_CUOTA, r.cuotaTotal(), completo);
        total(sb, TOTAL_CUOTA_REDONDEADA, r.cuotaRedondeada(), completo);
        for (Linea l : r.lineas()) {
            sb.append(fila(TIPO_DETALLE, str(l.fechaComprobante()), l.cxpNumero(), l.proveedorCedula(), l.proveedorNombre(),
                l.regimenProveedor(), l.numeroComprobante(), l.claveComprobante(), l.cuentaCodigo(), l.codigoTarifa(),
                str(l.moneda()), plano(l.tipoCambio()), dec(l.base()), dec(l.iva()), dec(l.baseCrc()), dec(l.ivaCrc()),
                dec(l.totalCrc()), dec(computable(l)), l.categoria() == null ? "" : l.categoria().name(), "", "", "",
                l.incluida() ? "SI" : "NO", l.motivo()));
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void total(StringBuilder sb, String nombre, BigDecimal valor, boolean completo) {
        sb.append(fila(TIPO_TOTAL, "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", "", nombre, "", "",
            completo ? dec(valor) : "", "", completo ? "" : MENSAJE_INCOMPLETO));
    }

    private static String fila(String... campos) {
        if (campos.length != COLUMNAS_CSV.size()) {
            throw new IllegalStateException("Fila de CSV con " + campos.length + " columnas; se esperaban " + COLUMNAS_CSV.size());
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < campos.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapar(campos[i]));
        }
        return sb.append("\r\n").toString();
    }

    /** Escapa comillas, comas y saltos de línea; y neutraliza el texto que una hoja de cálculo leería como fórmula. */
    static String escapar(String valor) {
        if (valor == null || valor.isEmpty()) {
            return "";
        }
        String v = valor;
        char c = v.charAt(0);
        if (c == '=' || c == '+' || c == '@' || c == '\t' || c == '\r' || (c == '-' && !v.matches("-?\\d+(\\.\\d+)?"))) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    public byte[] pdf(D105Resultado r) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Document doc = new Document(new PdfDocument(new PdfWriter(out)), PageSize.A4.rotate())) {
            doc.add(new Paragraph("D-105 " + rango(r)).setFontSize(16).setBold().setTextAlignment(TextAlignment.CENTER));
            doc.add(new Paragraph("Estado: " + r.estado() + " | Tramo de parámetros desde " + r.tramo().vigenteDesde()
                + " | Días excluidos por régimen: " + r.diasExcluidos()).setFontSize(9));
            DeviceRgb color = new DeviceRgb(52, 58, 64);
            Table resumen = new Table(UnitValue.createPercentArray(new float[]{26, 8, 15, 15, 17, 9, 10})).useAllAvailableWidth();
            for (String t : List.of("Categoría", "Líneas", "Base CRC", "IVA CRC", "Monto computable CRC", "Factor", "Cuota")) {
                resumen.addHeaderCell(cabecera(t, color));
            }
            for (ResumenCategoria c : r.resumen()) {
                resumen.addCell(celda(c.categoria().getEtiqueta()));
                resumen.addCell(celda(String.valueOf(c.lineas())));
                resumen.addCell(celda(dec(c.baseCrc())));
                resumen.addCell(celda(dec(c.ivaCrc())));
                resumen.addCell(celda(dec(c.montoComputable())));
                resumen.addCell(celda(plano(c.factor())));
                resumen.addCell(celda(dec(c.cuota())));
            }
            doc.add(resumen);
            if (r.estado() == D105Resultado.Estado.INCOMPLETO) {
                doc.add(new Paragraph(MENSAJE_INCOMPLETO).setBold().setFontSize(10));
            } else {
                doc.add(new Paragraph("Total computable: " + dec(r.totalComputable()) + " | Cuota de IVA: " + dec(r.cuotaIva())
                    + " | Renta: " + dec(r.renta()) + " | Cuota total: " + dec(r.cuotaTotal())).setFontSize(10));
                doc.add(new Paragraph("Cuota total redondeada: " + dec(r.cuotaRedondeada())).setBold().setFontSize(11));
            }
            for (Aviso a : r.avisos()) {
                doc.add(new Paragraph("• " + a.mensaje()).setFontSize(8));
            }
            doc.add(new Paragraph("Detalle").setBold().setFontSize(12).setMarginTop(8));
            Table det = new Table(UnitValue.createPercentArray(new float[]{8, 8, 11, 6, 5, 8, 8, 8, 9, 7, 7, 15}))
                .useAllAvailableWidth();
            for (String t : List.of("Fecha", "CxP", "Proveedor", "Cuenta", "Tarifa", "Base", "IVA", "Total CRC", "Computable",
                "Categoría", "Incluida", "Motivo")) {
                det.addHeaderCell(cabecera(t, color));
            }
            for (Linea l : r.lineas()) {
                det.addCell(celda(str(l.fechaComprobante())));
                det.addCell(celda(l.cxpNumero()));
                det.addCell(celda(l.proveedorNombre()));
                det.addCell(celda(l.cuentaCodigo()));
                det.addCell(celda(l.codigoTarifa()));
                det.addCell(celda(dec(l.base())));
                det.addCell(celda(dec(l.iva())));
                det.addCell(celda(dec(l.totalCrc())));
                det.addCell(celda(dec(computable(l))));
                det.addCell(celda(l.categoria() == null ? "" : l.categoria().name()));
                det.addCell(celda(l.incluida() ? "Sí" : "No"));
                det.addCell(celda(l.motivo()));
            }
            doc.add(det);
        }
        return out.toByteArray();
    }

    private static Cell cabecera(String texto, DeviceRgb color) {
        return new Cell().add(new Paragraph(texto).setBold().setFontSize(8).setFontColor(ColorConstants.WHITE))
            .setBackgroundColor(color).setTextAlignment(TextAlignment.CENTER).setPadding(3);
    }

    private static Paragraph celda(String texto) {
        return new Paragraph(texto == null ? "" : texto).setFontSize(7);
    }

    private static String rango(D105Resultado r) {
        return r.desde() + " a " + r.hasta();
    }

    /** Monto computable de una línea: solo cuenta (y se exporta) si la línea está incluida. */
    private static BigDecimal computable(Linea l) {
        return l.incluida() ? l.montoComputableCrc() : null;
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString();
    }

    /** Monto a dos decimales con punto, sin separador de miles; vacío si es nulo. */
    static String dec(BigDecimal v) {
        return v == null ? "" : v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String plano(BigDecimal v) {
        return v == null ? "" : v.toPlainString();
    }
}
