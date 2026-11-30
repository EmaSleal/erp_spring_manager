package api.astro.whats_orders_manager.modules.reportes.util;

import api.astro.whats_orders_manager.shared.service.MonedaService;
import org.apache.poi.ss.usermodel.*;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Estilos y celdas compartidos de los reportes en Excel. Los montos contables son siempre celdas numéricas con el
 * formato de la moneda funcional ({@value #FORMATO_MONEDA}), nunca texto (ADR-082 §2).
 */
public final class EstilosExcel {

    /** Formato de los montos de la contabilidad: símbolo de la moneda funcional, miles y dos decimales. */
    public static final String FORMATO_MONEDA = MonedaService.SIMBOLO_FUNCIONAL + "#,##0.00";

    private EstilosExcel() {
    }

    public static CellStyle titulo(Workbook libro) {
        CellStyle estilo = libro.createCellStyle();
        Font fuente = libro.createFont();
        fuente.setBold(true);
        fuente.setFontHeightInPoints((short) 14);
        estilo.setFont(fuente);
        return estilo;
    }

    public static CellStyle encabezado(Workbook libro) {
        CellStyle estilo = libro.createCellStyle();
        Font fuente = libro.createFont();
        fuente.setBold(true);
        fuente.setColor(IndexedColors.WHITE.getIndex());
        estilo.setFont(fuente);
        estilo.setFillForegroundColor(IndexedColors.GREY_80_PERCENT.getIndex());
        estilo.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        estilo.setAlignment(HorizontalAlignment.CENTER);
        estilo.setBorderBottom(BorderStyle.THIN);
        return estilo;
    }

    public static CellStyle moneda(Workbook libro) {
        CellStyle estilo = libro.createCellStyle();
        estilo.setDataFormat(libro.createDataFormat().getFormat(FORMATO_MONEDA));
        return estilo;
    }

    public static CellStyle monedaNegrita(Workbook libro) {
        CellStyle estilo = moneda(libro);
        Font fuente = libro.createFont();
        fuente.setBold(true);
        estilo.setFont(fuente);
        return estilo;
    }

    public static CellStyle negrita(Workbook libro) {
        CellStyle estilo = libro.createCellStyle();
        Font fuente = libro.createFont();
        fuente.setBold(true);
        estilo.setFont(fuente);
        return estilo;
    }

    /** Celda numérica con el monto a dos decimales y el estilo de moneda recibido (un monto nulo es cero). */
    public static void monto(Row fila, int columna, BigDecimal monto, CellStyle estiloMoneda) {
        Cell celda = fila.createCell(columna, CellType.NUMERIC);
        celda.setCellValue((monto != null ? monto : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP).doubleValue());
        celda.setCellStyle(estiloMoneda);
    }

    public static void texto(Row fila, int columna, String texto) {
        fila.createCell(columna, CellType.STRING).setCellValue(texto != null ? texto : "");
    }

    public static void texto(Row fila, int columna, String texto, CellStyle estilo) {
        Cell celda = fila.createCell(columna, CellType.STRING);
        celda.setCellValue(texto != null ? texto : "");
        celda.setCellStyle(estilo);
    }
}
