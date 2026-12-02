package api.astro.whats_orders_manager.modules.contabilidad.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.NaturalezaCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * T-072 (criterio 7): las cuentas del RTS aparecen en los reportes sin cambiar el reporte del régimen general. El estado de
 * resultados agrupa por tipo de cuenta y no tiene una línea «utilidad antes de impuestos»: 5.1.03.001 (cuota IVA) y 5.4.01.001
 * (renta) salen con las demás cuentas EGRESO y restan de la utilidad; el balance general muestra 2.1.02.003 y 2.1.02.004 como
 * pasivos y cuadra con la utilidad del ejercicio. Ver la nota de diseño: 5.4 queda como un egreso más (decisión del contador).
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-072 — cuentas del RTS en el Estado de Resultados y el Balance General")
class ReportesCuentasRtsTest {

    private static final LocalDate INICIO = LocalDate.of(2027, 1, 1);
    private static final LocalDate FIN = LocalDate.of(2027, 3, 31);
    private static final LocalDate ORIGEN = LocalDate.of(1900, 1, 1);

    @Mock private CuentaContableRepository cuentaRepository;
    @Mock private DetalleAsientoRepository detalleRepository;
    @InjectMocks private CalculoContableService service;

    private final CuentaContable gastoIva = cuenta(1L, "5.1.03.001", "Cuota del régimen simplificado (IVA)", TipoCuenta.EGRESO,
            NaturalezaCuenta.DEUDORA);
    private final CuentaContable gastoRenta = cuenta(2L, "5.4.01.001", "Impuesto sobre la renta (régimen simplificado)",
            TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);
    private final CuentaContable ivaPorPagar = cuenta(3L, "2.1.02.003", "IVA del régimen simplificado por pagar", TipoCuenta.PASIVO,
            NaturalezaCuenta.ACREEDORA);
    private final CuentaContable rentaPorPagar = cuenta(4L, "2.1.02.004",
            "Impuesto sobre la renta del régimen simplificado por pagar", TipoCuenta.PASIVO, NaturalezaCuenta.ACREEDORA);

    @Test
    @DisplayName("Estado de Resultados: la cuota IVA y la renta del RTS salen entre los egresos y restan de la utilidad")
    void estadoDeResultados() {
        lenient().when(cuentaRepository.findByTipo(TipoCuenta.INGRESO)).thenReturn(List.of());
        lenient().when(cuentaRepository.findByTipo(TipoCuenta.EGRESO)).thenReturn(List.of(gastoIva, gastoRenta));
        lenient().when(cuentaRepository.findByTipoAndActiva(TipoCuenta.INGRESO, true)).thenReturn(List.of());
        lenient().when(cuentaRepository.findByTipoAndActiva(TipoCuenta.EGRESO, true)).thenReturn(List.of(gastoIva, gastoRenta));
        for (CuentaContable c : List.of(gastoIva, gastoRenta)) {
            BigDecimal monto = c == gastoIva ? bd("100.00") : bd("50.00");
            lenient().when(detalleRepository.calcularTotalDebitosCuentaSinCierreAnual(c.getIdCuenta(), INICIO, FIN)).thenReturn(monto);
            lenient().when(detalleRepository.calcularTotalCreditosCuentaSinCierreAnual(c.getIdCuenta(), INICIO, FIN))
                    .thenReturn(bd("0.00"));
            lenient().when(detalleRepository.calcularSaldoCuentaPeriodo(c.getIdCuenta(), INICIO, FIN)).thenReturn(monto);
        }

        Map<String, Object> estado = service.generarEstadoResultados(INICIO, FIN);

        @SuppressWarnings("unchecked")
        List<SaldoCuenta> egresos = (List<SaldoCuenta>) estado.get("egresos");
        assertThat(egresos).extracting(s -> s.getCuenta().getCodigo()).containsExactlyInAnyOrder("5.1.03.001", "5.4.01.001");
        assertThat(saldoDe(egresos, "5.1.03.001")).isEqualByComparingTo("100.00");
        assertThat(saldoDe(egresos, "5.4.01.001")).isEqualByComparingTo("50.00");
        assertThat((BigDecimal) estado.get("totalEgresos")).isEqualByComparingTo("150.00");
        assertThat((BigDecimal) estado.get("utilidad")).isEqualByComparingTo("-150.00");
        // el reporte no distingue «utilidad antes de impuestos»: ninguna clave nueva
        assertThat(estado.keySet()).containsExactlyInAnyOrder("fechaInicio", "fechaFin", "ingresos", "totalIngresos", "egresos",
                "totalEgresos", "utilidad");
    }

    @Test
    @DisplayName("Balance General: 2.1.02.003 y 2.1.02.004 salen como pasivos con saldo acreedor y el balance cuadra con la utilidad")
    void balanceGeneral() {
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.ACTIVO, true)).thenReturn(List.of());
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.PASIVO, true)).thenReturn(List.of(ivaPorPagar, rentaPorPagar));
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.CAPITAL, true)).thenReturn(List.of());
        when(detalleRepository.calcularTotalDebitosCuenta(3L, ORIGEN, FIN)).thenReturn(bd("0.00"));
        when(detalleRepository.calcularTotalCreditosCuenta(3L, ORIGEN, FIN)).thenReturn(bd("100.00"));
        when(detalleRepository.calcularTotalDebitosCuenta(4L, ORIGEN, FIN)).thenReturn(bd("0.00"));
        when(detalleRepository.calcularTotalCreditosCuenta(4L, ORIGEN, FIN)).thenReturn(bd("50.00"));
        when(cuentaRepository.findByTipo(TipoCuenta.INGRESO)).thenReturn(List.of());
        when(cuentaRepository.findByTipo(TipoCuenta.EGRESO)).thenReturn(List.of(gastoIva, gastoRenta));
        for (CuentaContable c : List.of(gastoIva, gastoRenta)) {
            when(detalleRepository.calcularSaldoCuentaPeriodo(c.getIdCuenta(), ORIGEN, LocalDate.of(2026, 12, 31)))
                    .thenReturn(bd("0.00"));
            when(detalleRepository.calcularSaldoCuentaPeriodo(c.getIdCuenta(), INICIO, FIN))
                    .thenReturn(c == gastoIva ? bd("100.00") : bd("50.00"));
        }

        Map<String, Object> balance = service.generarBalanceGeneral(FIN);

        @SuppressWarnings("unchecked")
        List<SaldoCuenta> pasivos = (List<SaldoCuenta>) balance.get("pasivos");
        assertThat(saldoDe(pasivos, "2.1.02.003")).isEqualByComparingTo("100.00");
        assertThat(saldoDe(pasivos, "2.1.02.004")).isEqualByComparingTo("50.00");
        assertThat((BigDecimal) balance.get("totalPasivos")).isEqualByComparingTo("150.00");
        assertThat((BigDecimal) balance.get("utilidadEjercicio")).isEqualByComparingTo("-150.00");
        assertThat((BigDecimal) balance.get("totalPasivosCapital")).isEqualByComparingTo((BigDecimal) balance.get("totalActivos"));
    }

    private static BigDecimal saldoDe(List<SaldoCuenta> saldos, String codigo) {
        return saldos.stream().filter(s -> codigo.equals(s.getCuenta().getCodigo())).findFirst()
                .orElseThrow(() -> new AssertionError("No se encontró saldo para cuenta " + codigo)).getSaldo();
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private static CuentaContable cuenta(Long id, String codigo, String nombre, TipoCuenta tipo, NaturalezaCuenta naturaleza) {
        CuentaContable c = new CuentaContable();
        c.setIdCuenta(id);
        c.setCodigo(codigo);
        c.setNombre(nombre);
        c.setTipo(tipo);
        c.setNaturaleza(naturaleza);
        c.setNivel(4);
        c.setActiva(true);
        c.setAceptaMovimientos(true);
        return c;
    }
}
