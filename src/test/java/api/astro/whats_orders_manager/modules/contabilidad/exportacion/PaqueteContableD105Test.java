package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.ResumenD105;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T-073 (criterio 8): el paquete contable del último mes de un trimestre con declaración incluye la hoja «D-105» con el
 * resumen (estado, totales por impuesto, número TRIBU-CR y asientos); sin declaración, o sin proveedor, el libro no cambia.
 */
@DisplayName("T-073 — paquete contable: hoja D-105")
class PaqueteContableD105Test {

    private static final LocalDate DESDE = LocalDate.of(2027, 3, 1);
    private static final LocalDate HASTA = LocalDate.of(2027, 3, 31);

    private static PaqueteContableDatos datos(ResumenD105 d105) {
        Map<String, Object> resultados = new HashMap<>();
        resultados.put("ingresos", List.of());
        resultados.put("egresos", List.of());
        for (String k : List.of("totalIngresos", "totalEgresos", "utilidad")) {
            resultados.put(k, BigDecimal.ZERO);
        }
        Map<String, Object> balance = new HashMap<>();
        for (String k : List.of("activos", "pasivos", "capital")) {
            balance.put(k, List.of());
        }
        for (String k : List.of("totalActivos", "totalPasivos", "totalCapital", "resultadosAnterioresSinCerrar",
            "utilidadEjercicio", "totalPasivosCapital")) {
            balance.put(k, BigDecimal.ZERO);
        }
        return new PaqueteContableDatos(DESDE, HASTA, 0, List.of(), List.of(), List.of(), resultados, balance, null, List.of(), d105);
    }

    private static ResumenD105 resumen() {
        return new ResumenD105(2027, 1, "ORIGINAL", "PRESENTADA", new BigDecimal("1234.00"), new BigDecimal("567.00"),
            new BigDecimal("1801.00"), new BigDecimal("1801.00"), "TRIBU-998", LocalDate.of(2027, 4, 10), null, "ASI-2027-0007", null);
    }

    private static List<String> hojas(byte[] xlsx) throws Exception {
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            List<String> nombres = new ArrayList<>();
            libro.forEach(h -> nombres.add(h.getSheetName()));
            return nombres;
        }
    }

    @Test
    @DisplayName("con declaración vigente el libro trae la hoja D-105 (última) con estado, totales numéricos, TRIBU-CR, asiento y pie de control")
    void conDeclaracion() throws Exception {
        byte[] xlsx = PaqueteContableXlsx.generar(datos(resumen()), LocalDateTime.of(2027, 4, 11, 9, 0), "contador", "1.0");
        assertThat(hojas(xlsx)).containsExactly("Conciliación", "Diario", "Mayor", "Balance de comprobación", "Estado de resultados",
            "Balance General", "D-105");
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            Sheet h = libro.getSheet(PaqueteContableXlsx.HOJA_D105);
            Map<String, Cell> valores = new HashMap<>();
            String texto = "";
            for (Row r : h) {
                Cell a = r.getCell(0);
                Cell b = r.getCell(1);
                if (a != null && b != null) {
                    valores.put(a.getStringCellValue(), b);
                }
                if (a != null) {
                    texto += a.getStringCellValue() + "\n";
                }
            }
            assertThat(valores.get("Estado").getStringCellValue()).isEqualTo("PRESENTADA");
            assertThat(valores.get("Trimestre").getStringCellValue()).isEqualTo("2027-T1");
            assertThat(valores.get("Cuota de IVA del RTS").getNumericCellValue()).isEqualTo(1234.0);
            assertThat(valores.get("Renta del RTS").getNumericCellValue()).isEqualTo(567.0);
            assertThat(valores.get("Cuota total").getNumericCellValue()).isEqualTo(1801.0);
            assertThat(valores.get("Número de declaración TRIBU-CR").getStringCellValue()).isEqualTo("TRIBU-998");
            assertThat(valores.get("Asiento de la cuota").getStringCellValue()).isEqualTo("ASI-2027-0007");
            assertThat(texto).contains("Control").contains("Rango: 2027-03-01 a 2027-03-31");
        }
    }

    @Test
    @DisplayName("sin declaración el libro no cambia: las mismas hojas de siempre, sin D-105")
    void sinDeclaracion() throws Exception {
        byte[] xlsx = PaqueteContableXlsx.generar(datos(null), LocalDateTime.of(2027, 4, 11, 9, 0), "contador", "1.0");
        assertThat(hojas(xlsx)).containsExactly("Conciliación", "Diario", "Mayor", "Balance de comprobación", "Estado de resultados",
            "Balance General");
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("el servicio pide el resumen al proveedor con el rango; sin proveedor o sin resumen, d105 es null")
    void servicio() {
        CalculoContableService calculo = mock(CalculoContableService.class);
        ConciliacionContable conciliacion = mock(ConciliacionContable.class);
        when(conciliacion.controlar(any())).thenReturn(List.of());
        ObjectProvider<ProveedorResumenD105> con = mock(ObjectProvider.class);
        ObjectProvider<ProveedorResumenD105> sin = mock(ObjectProvider.class);
        ProveedorResumenD105 proveedor = mock(ProveedorResumenD105.class);
        when(con.getIfAvailable()).thenReturn(proveedor);
        when(proveedor.resumenDelUltimoMes(DESDE, HASTA)).thenReturn(Optional.of(resumen()));

        PaqueteContableService conD105 = new PaqueteContableService(calculo, mock(DetalleAsientoRepository.class),
            mock(AsientoContableRepository.class), mock(IvaPorTarifaService.class), conciliacion, con);
        PaqueteContableService sinProveedor = new PaqueteContableService(calculo, mock(DetalleAsientoRepository.class),
            mock(AsientoContableRepository.class), mock(IvaPorTarifaService.class), conciliacion, sin);

        assertThat(conD105.armar(DESDE, HASTA).d105()).isEqualTo(resumen());
        assertThat(sinProveedor.armar(DESDE, HASTA).d105()).isNull();
        when(proveedor.resumenDelUltimoMes(DESDE, HASTA)).thenReturn(Optional.empty());
        assertThat(conD105.armar(DESDE, HASTA).d105()).isNull();
    }
}
