package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.service.D105ExportService;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** T-070 criterios 15, 19: lo exportado coincide con el resultado del servicio de cálculo. */
@DisplayName("T-070 — D105ExportService: Excel, CSV y PDF")
class D105ExportServiceTest {

    private final D105ExportService servicio = new D105ExportService();

    private static double celdaNum(Sheet hoja, int fila, int col) {
        return hoja.getRow(fila).getCell(col).getNumericCellValue();
    }

    @Test
    @DisplayName("Excel: hojas Resumen y Detalle con los montos por categoría, renta, cuota y cuota redondeada del resultado")
    void excel() throws Exception {
        D105Resultado r = D105Fixtures.completo();
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(servicio.excel(r)))) {
            assertThat(libro.getSheetName(0)).isEqualTo("Resumen");
            assertThat(libro.getSheetName(1)).isEqualTo("Detalle");
            Sheet resumen = libro.getSheet("Resumen");
            // Fila 6 = encabezado; las seis categorías siguen en el orden del enum.
            for (int i = 0; i < r.resumen().size(); i++) {
                D105Resultado.ResumenCategoria c = r.resumen().get(i);
                assertThat(resumen.getRow(7 + i).getCell(0).getStringCellValue()).isEqualTo(c.categoria().getEtiqueta());
                assertThat(celdaNum(resumen, 7 + i, 4)).isEqualTo(c.montoComputable().doubleValue());
                assertThat(celdaNum(resumen, 7 + i, 6)).isEqualTo(c.cuota().doubleValue());
            }
            int f = 7 + r.resumen().size() + 1;
            assertThat(celdaNum(resumen, f, 4)).isEqualTo(r.totalComputable().doubleValue());
            assertThat(celdaNum(resumen, f + 1, 4)).isEqualTo(r.cuotaIva().doubleValue());
            assertThat(celdaNum(resumen, f + 2, 4)).isEqualTo(r.renta().doubleValue());
            assertThat(celdaNum(resumen, f + 3, 4)).isEqualTo(r.cuotaTotal().doubleValue());
            assertThat(celdaNum(resumen, f + 4, 4)).isEqualTo(r.cuotaRedondeada().doubleValue());
            Sheet detalle = libro.getSheet("Detalle");
            assertThat(detalle.getLastRowNum()).isEqualTo(r.lineas().size());
            assertThat(detalle.getRow(1).getCell(1).getStringCellValue()).isEqualTo("CXP-1");
            assertThat(celdaNum(detalle, 1, 14)).isEqualTo(2260000.00);
            assertThat(detalle.getRow(3).getCell(16).getStringCellValue()).isEqualTo("No");
            assertThat(detalle.getRow(3).getCell(14)).isNull();
        }
    }

    @Test
    @DisplayName("Excel INCOMPLETO: no hay cuota, solo el mensaje")
    void excelIncompleto() throws Exception {
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(servicio.excel(D105Fixtures.incompleto())))) {
            Sheet resumen = libro.getSheet("Resumen");
            boolean mensaje = false;
            for (int i = 0; i <= resumen.getLastRowNum(); i++) {
                if (resumen.getRow(i) != null && resumen.getRow(i).getCell(0) != null
                    && D105ExportService.MENSAJE_INCOMPLETO.equals(resumen.getRow(i).getCell(0).getStringCellValue())) {
                    mensaje = true;
                }
                if (resumen.getRow(i) != null && resumen.getRow(i).getCell(0) != null
                    && "Cuota total redondeada".equals(resumen.getRow(i).getCell(0).getStringCellValue())) {
                    throw new AssertionError("No debe haber cuota redondeada en un resultado INCOMPLETO");
                }
            }
            assertThat(mensaje).isTrue();
        }
    }

    /** Fila del CSV por nombre de columna. */
    record Fila(Map<String, String> valores) {
        String get(String columna) {
            return valores.get(columna);
        }
    }

    /** Lector RFC 4180 mínimo (comillas dobles, comas y saltos de línea dentro de comillas). */
    private static List<Fila> leerCsv(byte[] bytes) {
        String t = new String(bytes, StandardCharsets.UTF_8);
        List<List<String>> registros = new ArrayList<>();
        List<String> actual = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean comillas = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (comillas) {
                if (c == '"' && i + 1 < t.length() && t.charAt(i + 1) == '"') { campo.append('"'); i++; }
                else if (c == '"') comillas = false;
                else campo.append(c);
            } else if (c == '"') comillas = true;
            else if (c == ',') { actual.add(campo.toString()); campo.setLength(0); }
            else if (c == '\r') { /* se ignora; el salto es \n */ }
            else if (c == '\n') { actual.add(campo.toString()); campo.setLength(0); registros.add(actual); actual = new ArrayList<>(); }
            else campo.append(c);
        }
        assertThat(registros.get(0)).isEqualTo(D105ExportService.COLUMNAS_CSV);
        List<Fila> filas = new ArrayList<>();
        for (List<String> reg : registros.subList(1, registros.size())) {
            assertThat(reg).hasSize(D105ExportService.COLUMNAS_CSV.size());
            Map<String, String> m = new LinkedHashMap<>();
            for (int i = 0; i < reg.size(); i++) m.put(D105ExportService.COLUMNAS_CSV.get(i), reg.get(i));
            filas.add(new Fila(m));
        }
        return filas;
    }

    @Test
    @DisplayName("CSV: columnas fijas, UTF-8, escapado, y totales y cuotas por categoría iguales al resultado")
    void csv() throws Exception {
        D105Resultado r = D105Fixtures.completo();
        List<Fila> filas = leerCsv(servicio.csv(r));

        List<Fila> resumen = filas.stream().filter(x -> x.get("TIPO").equals("RESUMEN")).toList();
        assertThat(resumen).hasSize(6);
        for (int i = 0; i < 6; i++) {
            D105Resultado.ResumenCategoria c = r.resumen().get(i);
            assertThat(resumen.get(i).get("CATEGORIA")).isEqualTo(c.categoria().name());
            assertThat(new java.math.BigDecimal(resumen.get(i).get("MONTO_COMPUTABLE_CRC"))).isEqualByComparingTo(c.montoComputable());
            assertThat(new java.math.BigDecimal(resumen.get(i).get("CUOTA"))).isEqualByComparingTo(c.cuota());
            assertThat(new java.math.BigDecimal(resumen.get(i).get("FACTOR"))).isEqualByComparingTo(c.factor());
            assertThat(resumen.get(i).get("LINEAS")).isEqualTo(String.valueOf(c.lineas()));
        }
        assertThat(total(filas, "TOTAL_COMPUTABLE")).isEqualByComparingTo(r.totalComputable());
        assertThat(total(filas, "CUOTA_IVA")).isEqualByComparingTo(r.cuotaIva());
        assertThat(total(filas, "RENTA")).isEqualByComparingTo(r.renta());
        assertThat(total(filas, "CUOTA_TOTAL")).isEqualByComparingTo(r.cuotaTotal());
        assertThat(total(filas, "CUOTA_REDONDEADA")).isEqualByComparingTo(r.cuotaRedondeada());

        List<Fila> detalle = filas.stream().filter(x -> x.get("TIPO").equals("DETALLE")).toList();
        assertThat(detalle).hasSize(3);
        assertThat(detalle.get(0).get("PROVEEDOR")).isEqualTo("Proveedor, \"Uno\" S.A.");
        assertThat(detalle.get(2).get("INCLUIDA")).isEqualTo("NO");
        assertThat(detalle.get(2).get("MONTO_COMPUTABLE_CRC")).isEmpty(); // una línea excluida no aporta monto computable
        assertThat(detalle.get(2).get("MOTIVO")).isEqualTo("Cuenta fuera de las cuentas de compra");
        // La suma del detalle incluido por categoría es el monto computable del resumen.
        assertThat(detalle.stream().filter(x -> x.get("CATEGORIA").equals(CategoriaD105.CAT_13.name()))
            .map(x -> new java.math.BigDecimal(x.get("MONTO_COMPUTABLE_CRC"))).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add))
            .isEqualByComparingTo(r.resumen().get(0).montoComputable());
    }

    private static java.math.BigDecimal total(List<Fila> filas, String nombre) {
        Fila f = filas.stream().filter(x -> x.get("TIPO").equals("TOTAL") && x.get("CATEGORIA").equals(nombre)).findFirst().orElseThrow();
        return new java.math.BigDecimal(f.get("CUOTA"));
    }

    @Test
    @DisplayName("CSV INCOMPLETO: los totales salen vacíos con el mensaje; los subtotales se conservan")
    void csvIncompleto() throws Exception {
        List<Fila> filas = leerCsv(servicio.csv(D105Fixtures.incompleto()));
        List<Fila> totales = filas.stream().filter(x -> x.get("TIPO").equals("TOTAL")).toList();
        assertThat(totales).hasSize(5).allSatisfy(t -> {
            assertThat(t.get("CUOTA")).isEmpty();
            assertThat(t.get("MOTIVO")).isEqualTo(D105ExportService.MENSAJE_INCOMPLETO);
        });
        assertThat(filas.stream().filter(x -> x.get("TIPO").equals("RESUMEN")).toList().get(0).get("CUOTA")).isEqualTo("45200.00");
    }

    @Test
    @DisplayName("CSV: el texto que una hoja leería como fórmula se neutraliza")
    void csvFormulas() throws Exception {
        D105Resultado ok = D105Fixtures.completo();
        D105Resultado.Linea l = ok.lineas().get(0);
        D105Resultado.Linea peligrosa = new D105Resultado.Linea(l.fechaComprobante(), l.cxpId(), l.cxpNumero(), l.proveedorCedula(),
            "=HYPERLINK(\"x\")", l.regimenProveedor(), l.numeroComprobante(), l.claveComprobante(), l.cuentaCodigo(), l.cuentaNombre(),
            l.codigoTarifa(), l.moneda(), l.tipoCambio(), l.base(), l.iva(), l.baseCrc(), l.ivaCrc(), l.totalCrc(),
            l.montoComputableCrc(), l.categoria(), true, null, l.lineaId());
        D105Resultado r = new D105Resultado(ok.desde(), ok.hasta(), ok.tramo(), ok.intervalosSimplificado(), ok.intervalosExcluidos(),
            0, false, ok.estado(), List.of(peligrosa), ok.resumen(), ok.totalComputable(), ok.cuotaIva(), ok.renta(), ok.cuotaTotal(),
            ok.cuotaRedondeada(), ok.avisos(), 0);
        List<Fila> filas = leerCsv(servicio.csv(r));
        assertThat(filas.stream().filter(x -> x.get("TIPO").equals("DETALLE")).findFirst().orElseThrow().get("PROVEEDOR"))
            .startsWith("'=");
    }

    @Test
    @DisplayName("PDF: documento válido que contiene la cuota redondeada y la categoría")
    void pdf() throws Exception {
        D105Resultado r = D105Fixtures.completo();
        byte[] bytes = servicio.pdf(r);
        assertThat(new String(bytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        StringBuilder texto = new StringBuilder();
        try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(bytes)))) {
            for (int i = 1; i <= pdf.getNumberOfPages(); i++) {
                texto.append(PdfTextExtractor.getTextFromPage(pdf.getPage(i)));
            }
        }
        assertThat(texto.toString()).contains("73481.00").contains("2260000.00").contains("45200.00").contains("CXP-1");
    }
}
