package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.FilaDiario;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;
import api.astro.whats_orders_manager.modules.reportes.util.CsvEscritor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** T-068 (ADR-082 §2): CSV por reporte en UTF-8 con BOM, coma, punto decimal, sin símbolo y con encabezados en español. */
@DisplayName("T-068 — CSV del paquete contable")
class PaqueteContableCsvTest {

    private static PaqueteContableDatos datos() {
        CuentaContable caja = new CuentaContable();
        caja.setCodigo("1.1.01");
        caja.setNombre("Caja, general");
        Map<String, Object> resultados = new HashMap<>();
        resultados.put("ingresos", List.of());
        resultados.put("egresos", List.of());
        resultados.put("totalIngresos", BigDecimal.ZERO);
        resultados.put("totalEgresos", BigDecimal.ZERO);
        resultados.put("utilidad", BigDecimal.ZERO);
        Map<String, Object> balance = new HashMap<>();
        for (String k : List.of("activos", "pasivos", "capital")) {
            balance.put(k, List.of());
        }
        for (String k : List.of("totalActivos", "totalPasivos", "totalCapital", "resultadosAnterioresSinCerrar",
            "utilidadEjercicio", "totalPasivosCapital")) {
            balance.put(k, BigDecimal.ZERO);
        }
        return new PaqueteContableDatos(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), 1,
            List.of(new FilaDiario(LocalDate.of(2026, 11, 5), "ASI-1", "MANUAL", "Venta \"especial\", contado", "1.1.01",
                "Caja, general", new BigDecimal("1500.5"), BigDecimal.ZERO)),
            List.of(), List.of(new SaldoCuenta(caja, new BigDecimal("1500.50"), BigDecimal.ZERO)), resultados, balance, null, List.of());
    }

    private static String texto(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("el diario empieza con el BOM UTF-8, usa coma, escapa comillas y comas y escribe 1500.50 sin símbolo")
    void diario() {
        byte[] csv = PaqueteContableCsv.generar("diario", datos());
        assertThat(csv[0]).isEqualTo((byte) 0xEF);
        assertThat(csv[1]).isEqualTo((byte) 0xBB);
        assertThat(csv[2]).isEqualTo((byte) 0xBF);
        String[] lineas = texto(csv).substring(1).split("\r\n");
        assertThat(lineas[0]).isEqualTo("Fecha,Número,Tipo,Concepto,Cuenta,Nombre,Debe,Haber");
        assertThat(lineas[1]).isEqualTo("2026-11-05,ASI-1,MANUAL,\"Venta \"\"especial\"\", contado\",1.1.01,\"Caja, general\",1500.50,0.00");
        assertThat(texto(csv)).doesNotContain("₡");
    }

    @Test
    @DisplayName("cada reporte conocido produce un CSV con encabezados en español")
    void cadaReporte() {
        for (String reporte : List.of("mayor", "comprobacion", "resultados", "balance")) {
            byte[] csv = PaqueteContableCsv.generar(reporte, datos());
            assertThat(csv).as(reporte).isNotNull();
            assertThat(texto(csv)).startsWith("﻿");
        }
        assertThat(texto(PaqueteContableCsv.generar("comprobacion", datos())))
            .contains("Cuenta,Nombre,Debe,Haber,Saldo deudor,Saldo acreedor").contains("1.1.01,\"Caja, general\",1500.50,0.00,1500.50,0.00");
        assertThat(texto(PaqueteContableCsv.generar("balance", datos()))).contains("Sección,Cuenta,Nombre,Monto");
    }

    @Test
    @DisplayName("iva sin meses generales no tiene CSV y un reporte desconocido tampoco")
    void ivaYDesconocido() {
        assertThat(PaqueteContableCsv.generar("iva", datos())).isNull();
        assertThat(PaqueteContableCsv.generar("otro", datos())).isNull();
    }

    @Test
    @DisplayName("un texto que empieza con =, +, -, @, tabulación o retorno lleva comilla simple; los montos negativos no")
    void neutralizaFormulas() {
        String csv = texto(new CsvEscritor()
            .fila("=SUMA(A1)", "+1", "-1", "@x", "\tx", "normal", new BigDecimal("-1500.5"), 7, LocalDate.of(2026, 11, 5))
            .bytes());
        assertThat(csv).isEqualTo("\uFEFF'=SUMA(A1),'+1,'-1,'@x,'\tx,normal,-1500.50,7,2026-11-05\r\n");
    }
}
