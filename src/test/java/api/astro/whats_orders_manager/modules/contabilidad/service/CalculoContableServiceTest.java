package api.astro.whats_orders_manager.modules.contabilidad.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.NaturalezaCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService.SaldoCuenta;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias puras (Mockito) de {@link CalculoContableService}
 * enfocadas en el cálculo de saldos con signo según naturaleza contable (T-063).
 */
@ExtendWith(MockitoExtension.class)
class CalculoContableServiceTest {

    private static final LocalDate INICIO_MES = LocalDate.of(2026, 3, 1);
    private static final LocalDate FIN_MES = LocalDate.of(2026, 3, 31);

    @Mock
    private CuentaContableRepository cuentaRepository;

    @Mock
    private DetalleAsientoRepository detalleRepository;

    @InjectMocks
    private CalculoContableService service;

    @Test
    void contraIngreso4102RestaDeVentasEnEstadoResultadosYUtilidad() {
        CuentaContable ventas = cuenta(1L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable devoluciones = cuenta(2L, "4.1.02.001", "Devoluciones sobre Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.DEUDORA);

        stubPeriodo(List.of(
                movimiento(ventas, bd("0.00"), bd("100000.00")),
                movimiento(devoluciones, bd("10000.00"), bd("0.00"))
        ), INICIO_MES, FIN_MES);

        Map<String, Object> estado = service.generarEstadoResultados(INICIO_MES, FIN_MES);
        BigDecimal utilidadEjercicio = service.calcularUtilidadDelEjercicio(INICIO_MES, FIN_MES);

        @SuppressWarnings("unchecked")
        List<SaldoCuenta> ingresos = (List<SaldoCuenta>) estado.get("ingresos");

        assertThat(ingresos).hasSize(2);
        assertThat(saldoDe(ingresos, "4.1.01.001")).isEqualByComparingTo("100000.00");
        assertThat(saldoDe(ingresos, "4.1.02.001")).isEqualByComparingTo("-10000.00");
        assertThat((BigDecimal) estado.get("totalIngresos")).isEqualByComparingTo("90000.00");
        assertThat((BigDecimal) estado.get("totalEgresos")).isEqualByComparingTo("0.00");
        assertThat((BigDecimal) estado.get("utilidad")).isEqualByComparingTo("90000.00");
        assertThat(utilidadEjercicio).isEqualByComparingTo("90000.00");
    }

    @Test
    void gastoConSaldoAcreedorNetoYContraGastoRestanDelTotalDeEgresos() {
        CuentaContable gastoOperativo = cuenta(10L, "5.1.02.002", "Gastos Operativos",
                TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);
        CuentaContable gastoRevertido = cuenta(11L, "5.1.01", "Costo de Ventas",
                TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);
        CuentaContable devolucionesCompras = cuenta(12L, "5.3.01.003", "Devoluciones y descuentos s/compras",
                TipoCuenta.EGRESO, NaturalezaCuenta.ACREEDORA);

        stubPeriodo(List.of(
                movimiento(gastoOperativo, bd("40000.00"), bd("0.00")),
                movimiento(gastoRevertido, bd("10000.00"), bd("25000.00")),
                movimiento(devolucionesCompras, bd("0.00"), bd("5000.00"))
        ), INICIO_MES, FIN_MES);

        Map<String, Object> estadoSinIngresos = service.generarEstadoResultados(INICIO_MES, FIN_MES);

        @SuppressWarnings("unchecked")
        List<SaldoCuenta> egresos = (List<SaldoCuenta>) estadoSinIngresos.get("egresos");

        assertThat(egresos).hasSize(3);
        assertThat(saldoDe(egresos, "5.1.02.002")).isEqualByComparingTo("40000.00");
        assertThat(saldoDe(egresos, "5.1.01")).isEqualByComparingTo("-15000.00");
        assertThat(saldoDe(egresos, "5.3.01.003")).isEqualByComparingTo("-5000.00");
        assertThat((BigDecimal) estadoSinIngresos.get("totalEgresos")).isEqualByComparingTo("20000.00");
        assertThat((BigDecimal) estadoSinIngresos.get("utilidad")).isEqualByComparingTo("-20000.00");

        // Con ingresos netos de ₡90 000 (₡100 000 ventas - ₡10 000 NC) y egresos netos de ₡20 000 -> utilidad ₡70 000
        CuentaContable ventas = cuenta(1L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable devoluciones = cuenta(2L, "4.1.02.001", "Devoluciones sobre Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.DEUDORA);

        stubPeriodo(List.of(
                movimiento(ventas, bd("0.00"), bd("100000.00")),
                movimiento(devoluciones, bd("10000.00"), bd("0.00")),
                movimiento(gastoOperativo, bd("40000.00"), bd("0.00")),
                movimiento(gastoRevertido, bd("10000.00"), bd("25000.00")),
                movimiento(devolucionesCompras, bd("0.00"), bd("5000.00"))
        ), INICIO_MES, FIN_MES);

        Map<String, Object> estadoConIngresos = service.generarEstadoResultados(INICIO_MES, FIN_MES);
        assertThat((BigDecimal) estadoConIngresos.get("totalIngresos")).isEqualByComparingTo("90000.00");
        assertThat((BigDecimal) estadoConIngresos.get("totalEgresos")).isEqualByComparingTo("20000.00");
        assertThat((BigDecimal) estadoConIngresos.get("utilidad")).isEqualByComparingTo("70000.00");
    }

    @Test
    void utilidadNetaCoincideConVariacionDeCuentasDeResultadoEnBalanceComprobacion() {
        CuentaContable bancos = cuenta(1L, "1.1.02.001", "Bancos",
                TipoCuenta.ACTIVO, NaturalezaCuenta.DEUDORA);
        CuentaContable proveedores = cuenta(2L, "2.1.02.001", "Cuentas por Pagar",
                TipoCuenta.PASIVO, NaturalezaCuenta.ACREEDORA);
        CuentaContable ventas = cuenta(3L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable devoluciones = cuenta(4L, "4.1.02.001", "Devoluciones sobre Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.DEUDORA);
        CuentaContable gastoOperativo = cuenta(5L, "5.1.02.002", "Gastos Operativos",
                TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);
        CuentaContable gastoRevertido = cuenta(6L, "5.1.01", "Costo de Ventas",
                TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);

        // Partida doble cuadrada: Total Debe = 185,000.00 == Total Haber = 185,000.00
        List<MovimientoFixture> movimientos = List.of(
                movimiento(bancos, bd("115000.00"), bd("30000.00")),
                movimiento(proveedores, bd("10000.00"), bd("30000.00")),
                movimiento(ventas, bd("0.00"), bd("100000.00")),
                movimiento(devoluciones, bd("10000.00"), bd("0.00")),
                movimiento(gastoOperativo, bd("40000.00"), bd("0.00")),
                movimiento(gastoRevertido, bd("10000.00"), bd("25000.00"))
        );

        stubPeriodo(movimientos, INICIO_MES, FIN_MES);

        List<SaldoCuenta> balanceComprobacion = service.generarBalanceComprobacion(INICIO_MES, FIN_MES);
        Map<String, Object> estadoResultados = service.generarEstadoResultados(INICIO_MES, FIN_MES);
        BigDecimal utilidadEjercicio = service.calcularUtilidadDelEjercicio(INICIO_MES, FIN_MES);

        BigDecimal totalDebeBc = balanceComprobacion.stream()
                .map(SaldoCuenta::getDebe)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalHaberBc = balanceComprobacion.stream()
                .map(SaldoCuenta::getHaber)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(totalDebeBc).isEqualByComparingTo("185000.00");
        assertThat(totalHaberBc).isEqualByComparingTo("185000.00");

        BigDecimal variacionResultadosPorHaberMenosDebe = balanceComprobacion.stream()
                .filter(s -> s.getCuenta().getTipo().esDeResultados())
                .map(s -> s.getHaber().subtract(s.getDebe()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal variacionResultadosPorSaldos = balanceComprobacion.stream()
                .filter(s -> s.getCuenta().getTipo().esDeResultados())
                .map(s -> s.getSaldoAcreedor().subtract(s.getSaldoDeudor()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal utilidadEstado = (BigDecimal) estadoResultados.get("utilidad");

        assertThat(variacionResultadosPorHaberMenosDebe).isEqualByComparingTo("65000.00");
        assertThat(variacionResultadosPorSaldos).isEqualByComparingTo("65000.00");
        assertThat(utilidadEstado).isEqualByComparingTo(variacionResultadosPorHaberMenosDebe);
        assertThat(utilidadEjercicio).isEqualByComparingTo(variacionResultadosPorHaberMenosDebe);
    }

    @Test
    void notasCreditoMayoresQueVentasGeneranIngresosNegativosYPerdidaNeta() {
        CuentaContable ventas = cuenta(1L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable devoluciones = cuenta(2L, "4.1.02.001", "Devoluciones sobre Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.DEUDORA);
        CuentaContable gastos = cuenta(3L, "5.1.02.002", "Gastos Operativos",
                TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);

        stubPeriodo(List.of(
                movimiento(ventas, bd("0.00"), bd("20000.00")),
                movimiento(devoluciones, bd("35000.00"), bd("0.00")),
                movimiento(gastos, bd("5000.00"), bd("0.00"))
        ), INICIO_MES, FIN_MES);

        Map<String, Object> estado = service.generarEstadoResultados(INICIO_MES, FIN_MES);
        BigDecimal utilidadEjercicio = service.calcularUtilidadDelEjercicio(INICIO_MES, FIN_MES);

        assertThat((BigDecimal) estado.get("totalIngresos")).isEqualByComparingTo("-15000.00");
        assertThat((BigDecimal) estado.get("totalEgresos")).isEqualByComparingTo("5000.00");
        assertThat((BigDecimal) estado.get("utilidad")).isEqualByComparingTo("-20000.00");
        assertThat(utilidadEjercicio).isEqualByComparingTo("-20000.00");
    }

    @Test
    void balanceGeneralConservaSignoNegativoEnPasivoDeudorYPerdidaAcumuladaYCuadraEcuacion() {
        LocalDate fechaCorte = LocalDate.of(2026, 3, 31);
        LocalDate inicioAnio = LocalDate.of(2026, 1, 1);
        LocalDate origenHistorico = LocalDate.of(1900, 1, 1);

        CuentaContable bancos = cuenta(1L, "1.1.02.001", "Bancos",
                TipoCuenta.ACTIVO, NaturalezaCuenta.DEUDORA);
        CuentaContable proveedores = cuenta(2L, "2.1.02.001", "Proveedores",
                TipoCuenta.PASIVO, NaturalezaCuenta.ACREEDORA);
        CuentaContable pasivoSaldoDeudor = cuenta(3L, "2.1.08.001", "IVA por Pagar",
                TipoCuenta.PASIVO, NaturalezaCuenta.ACREEDORA);
        CuentaContable capitalSocial = cuenta(4L, "3.1.01", "Capital Social",
                TipoCuenta.CAPITAL, NaturalezaCuenta.ACREEDORA);
        CuentaContable utilidadesRetenidas = cuenta(5L, "3.2.01", "Utilidades Retenidas",
                TipoCuenta.CAPITAL, NaturalezaCuenta.ACREEDORA);
        CuentaContable ventas = cuenta(6L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable devoluciones = cuenta(7L, "4.1.02.001", "Devoluciones sobre Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.DEUDORA);

        // Cuadrado global: DR = 100k + 15k + 20k + 25k = 160k; CR = 60k + 5k + 80k + 15k = 160k
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.ACTIVO, true)).thenReturn(List.of(bancos));
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.PASIVO, true))
                .thenReturn(List.of(proveedores, pasivoSaldoDeudor));
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.CAPITAL, true))
                .thenReturn(List.of(capitalSocial, utilidadesRetenidas));

        stubDebitoCredito(bancos, origenHistorico, fechaCorte, bd("100000.00"), bd("0.00"));
        stubDebitoCredito(proveedores, origenHistorico, fechaCorte, bd("0.00"), bd("60000.00"));
        stubDebitoCredito(pasivoSaldoDeudor, origenHistorico, fechaCorte, bd("15000.00"), bd("5000.00"));
        stubDebitoCredito(capitalSocial, origenHistorico, fechaCorte, bd("0.00"), bd("80000.00"));
        stubDebitoCredito(utilidadesRetenidas, origenHistorico, fechaCorte, bd("20000.00"), bd("0.00"));

        when(cuentaRepository.findByTipo(TipoCuenta.INGRESO)).thenReturn(List.of(ventas, devoluciones));
        when(cuentaRepository.findByTipo(TipoCuenta.EGRESO)).thenReturn(List.of());
        // Sin asientos previos a 2026 (origen hasta 2025-12-31 en cero)
        LocalDate finAnioAnterior = LocalDate.of(2025, 12, 31);
        when(detalleRepository.calcularSaldoCuentaPeriodo(ventas.getIdCuenta(), origenHistorico, finAnioAnterior))
                .thenReturn(bd("0.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(devoluciones.getIdCuenta(), origenHistorico, finAnioAnterior))
                .thenReturn(bd("0.00"));
        // calcularSaldoCuentaPeriodo devuelve (debe - haber)
        when(detalleRepository.calcularSaldoCuentaPeriodo(ventas.getIdCuenta(), inicioAnio, fechaCorte))
                .thenReturn(bd("-15000.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(devoluciones.getIdCuenta(), inicioAnio, fechaCorte))
                .thenReturn(bd("25000.00"));

        Map<String, Object> balance = service.generarBalanceGeneral(fechaCorte);

        @SuppressWarnings("unchecked")
        List<SaldoCuenta> pasivos = (List<SaldoCuenta>) balance.get("pasivos");
        @SuppressWarnings("unchecked")
        List<SaldoCuenta> capital = (List<SaldoCuenta>) balance.get("capital");

        assertThat(saldoDe(pasivos, "2.1.02.001")).isEqualByComparingTo("60000.00");
        assertThat(saldoDe(pasivos, "2.1.08.001")).isEqualByComparingTo("-10000.00");
        assertThat(saldoDe(capital, "3.1.01")).isEqualByComparingTo("80000.00");
        assertThat(saldoDe(capital, "3.2.01")).isEqualByComparingTo("-20000.00");

        BigDecimal totalActivos = (BigDecimal) balance.get("totalActivos");
        BigDecimal totalPasivos = (BigDecimal) balance.get("totalPasivos");
        BigDecimal totalCapital = (BigDecimal) balance.get("totalCapital");
        BigDecimal resultadosAnteriores = (BigDecimal) balance.get("resultadosAnterioresSinCerrar");
        BigDecimal utilidadEjercicio = (BigDecimal) balance.get("utilidadEjercicio");
        BigDecimal totalPasivosCapital = (BigDecimal) balance.get("totalPasivosCapital");

        assertThat(totalActivos).isEqualByComparingTo("100000.00");
        assertThat(totalPasivos).isEqualByComparingTo("50000.00");
        assertThat(totalCapital).isEqualByComparingTo("60000.00");
        assertThat(resultadosAnteriores).isEqualByComparingTo("0.00");
        assertThat(utilidadEjercicio).isEqualByComparingTo("-10000.00");
        assertThat(totalPasivosCapital).isEqualByComparingTo(totalActivos);
    }

    @Test
    void balanceGeneral2027SeparaResultadosAnterioresSinCerrarYUtilidadEjercicioYCuadra() {
        LocalDate origen = LocalDate.of(1900, 1, 1);
        LocalDate fin2026 = LocalDate.of(2026, 12, 31);
        LocalDate inicio2027 = LocalDate.of(2027, 1, 1);
        LocalDate fechaCorte = LocalDate.of(2027, 6, 30);

        CuentaContable bancos = cuenta(1L, "1.1.02.001", "Bancos",
                TipoCuenta.ACTIVO, NaturalezaCuenta.DEUDORA);
        CuentaContable ventas = cuenta(2L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable gastos = cuenta(3L, "5.1.02.002", "Gastos Operativos",
                TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);

        // 2026: ventas ₡100 000 y gastos ₡30 000 (utilidad ₡70 000); 2027: ventas ₡50 000
        // Activo acumulado (Bancos): DR 150 000 - CR 30 000 = 120 000
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.ACTIVO, true)).thenReturn(List.of(bancos));
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.PASIVO, true)).thenReturn(List.of());
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.CAPITAL, true)).thenReturn(List.of());
        stubDebitoCredito(bancos, origen, fechaCorte, bd("150000.00"), bd("30000.00"));

        when(cuentaRepository.findByTipo(TipoCuenta.INGRESO)).thenReturn(List.of(ventas));
        when(cuentaRepository.findByTipo(TipoCuenta.EGRESO)).thenReturn(List.of(gastos));
        when(detalleRepository.calcularSaldoCuentaPeriodo(ventas.getIdCuenta(), origen, fin2026))
                .thenReturn(bd("-100000.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(gastos.getIdCuenta(), origen, fin2026))
                .thenReturn(bd("30000.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(ventas.getIdCuenta(), inicio2027, fechaCorte))
                .thenReturn(bd("-50000.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(gastos.getIdCuenta(), inicio2027, fechaCorte))
                .thenReturn(bd("0.00"));

        Map<String, Object> balance = service.generarBalanceGeneral(fechaCorte);

        assertThat((BigDecimal) balance.get("resultadosAnterioresSinCerrar")).isEqualByComparingTo("70000.00");
        assertThat((BigDecimal) balance.get("utilidadEjercicio")).isEqualByComparingTo("50000.00");
        assertThat((BigDecimal) balance.get("totalActivos")).isEqualByComparingTo("120000.00");
        assertThat((BigDecimal) balance.get("totalPasivosCapital")).isEqualByComparingTo("120000.00");
        assertThat((BigDecimal) balance.get("totalActivos"))
                .isEqualByComparingTo((BigDecimal) balance.get("totalPasivosCapital"));
    }

    @Test
    void balanceGeneral2027TrasTrasladoManualACapital3201DejaResultadosAnterioresEnCeroYCuadra() {
        LocalDate origen = LocalDate.of(1900, 1, 1);
        LocalDate fin2026 = LocalDate.of(2026, 12, 31);
        LocalDate inicio2027 = LocalDate.of(2027, 1, 1);
        LocalDate fechaCorte = LocalDate.of(2027, 6, 30);

        CuentaContable bancos = cuenta(1L, "1.1.02.001", "Bancos",
                TipoCuenta.ACTIVO, NaturalezaCuenta.DEUDORA);
        CuentaContable utilidadesRetenidas = cuenta(2L, "3.2.01", "Utilidades Retenidas",
                TipoCuenta.CAPITAL, NaturalezaCuenta.ACREEDORA);
        CuentaContable ventas = cuenta(3L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable gastos = cuenta(4L, "5.1.02.002", "Gastos Operativos",
                TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);

        // Asiento manual del 2026-12-31 salda resultados 2026 y acredita ₡70 000 en 3.2.01
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.ACTIVO, true)).thenReturn(List.of(bancos));
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.PASIVO, true)).thenReturn(List.of());
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.CAPITAL, true)).thenReturn(List.of(utilidadesRetenidas));
        stubDebitoCredito(bancos, origen, fechaCorte, bd("150000.00"), bd("30000.00"));
        stubDebitoCredito(utilidadesRetenidas, origen, fechaCorte, bd("0.00"), bd("70000.00"));

        when(cuentaRepository.findByTipo(TipoCuenta.INGRESO)).thenReturn(List.of(ventas));
        when(cuentaRepository.findByTipo(TipoCuenta.EGRESO)).thenReturn(List.of(gastos));
        when(detalleRepository.calcularSaldoCuentaPeriodo(ventas.getIdCuenta(), origen, fin2026))
                .thenReturn(bd("0.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(gastos.getIdCuenta(), origen, fin2026))
                .thenReturn(bd("0.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(ventas.getIdCuenta(), inicio2027, fechaCorte))
                .thenReturn(bd("-50000.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(gastos.getIdCuenta(), inicio2027, fechaCorte))
                .thenReturn(bd("0.00"));

        Map<String, Object> balance = service.generarBalanceGeneral(fechaCorte);

        @SuppressWarnings("unchecked")
        List<SaldoCuenta> capital = (List<SaldoCuenta>) balance.get("capital");

        assertThat((BigDecimal) balance.get("resultadosAnterioresSinCerrar")).isEqualByComparingTo("0.00");
        assertThat(saldoDe(capital, "3.2.01")).isEqualByComparingTo("70000.00");
        assertThat((BigDecimal) balance.get("totalCapital")).isEqualByComparingTo("70000.00");
        assertThat((BigDecimal) balance.get("utilidadEjercicio")).isEqualByComparingTo("50000.00");
        assertThat((BigDecimal) balance.get("totalActivos")).isEqualByComparingTo("120000.00");
        assertThat((BigDecimal) balance.get("totalPasivosCapital")).isEqualByComparingTo("120000.00");
    }

    @Test
    void balanceGeneralConservaSignoNegativoEnPerdidasDeEjerciciosAnterioresYDelEjercicio() {
        LocalDate origen = LocalDate.of(1900, 1, 1);
        LocalDate fin2026 = LocalDate.of(2026, 12, 31);
        LocalDate inicio2027 = LocalDate.of(2027, 1, 1);
        LocalDate fechaCorte = LocalDate.of(2027, 6, 30);

        CuentaContable bancos = cuenta(1L, "1.1.02.001", "Bancos",
                TipoCuenta.ACTIVO, NaturalezaCuenta.DEUDORA);
        CuentaContable capitalSocial = cuenta(2L, "3.1.01", "Capital Social",
                TipoCuenta.CAPITAL, NaturalezaCuenta.ACREEDORA);
        CuentaContable ventas = cuenta(3L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable gastos = cuenta(4L, "5.1.02.002", "Gastos Operativos",
                TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);

        // Capital 100 000, pérdida 2026 -20 000, pérdida 2027 -10 000 => Activos = 70 000
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.ACTIVO, true)).thenReturn(List.of(bancos));
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.PASIVO, true)).thenReturn(List.of());
        when(cuentaRepository.findByTipoAndActiva(TipoCuenta.CAPITAL, true)).thenReturn(List.of(capitalSocial));
        stubDebitoCredito(bancos, origen, fechaCorte, bd("100000.00"), bd("30000.00"));
        stubDebitoCredito(capitalSocial, origen, fechaCorte, bd("0.00"), bd("100000.00"));

        when(cuentaRepository.findByTipo(TipoCuenta.INGRESO)).thenReturn(List.of(ventas));
        when(cuentaRepository.findByTipo(TipoCuenta.EGRESO)).thenReturn(List.of(gastos));
        when(detalleRepository.calcularSaldoCuentaPeriodo(ventas.getIdCuenta(), origen, fin2026))
                .thenReturn(bd("-10000.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(gastos.getIdCuenta(), origen, fin2026))
                .thenReturn(bd("30000.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(ventas.getIdCuenta(), inicio2027, fechaCorte))
                .thenReturn(bd("0.00"));
        when(detalleRepository.calcularSaldoCuentaPeriodo(gastos.getIdCuenta(), inicio2027, fechaCorte))
                .thenReturn(bd("10000.00"));

        Map<String, Object> balance = service.generarBalanceGeneral(fechaCorte);

        assertThat((BigDecimal) balance.get("resultadosAnterioresSinCerrar")).isEqualByComparingTo("-20000.00");
        assertThat((BigDecimal) balance.get("utilidadEjercicio")).isEqualByComparingTo("-10000.00");
        assertThat((BigDecimal) balance.get("totalActivos")).isEqualByComparingTo("70000.00");
        assertThat((BigDecimal) balance.get("totalPasivosCapital")).isEqualByComparingTo("70000.00");
    }

    @Test
    void obtenerEstadisticasMantieneCalculoDeUtilidadDelMesYDelAnioSinAcumularAniosAnteriores() {
        LocalDate hoy = LocalDate.now();
        LocalDate inicioMes = hoy.withDayOfMonth(1);
        LocalDate inicioAnio = LocalDate.of(hoy.getYear(), 1, 1);

        CuentaContable ventas = cuenta(1L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable gastos = cuenta(2L, "5.1.02.002", "Gastos Operativos",
                TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);

        when(cuentaRepository.count()).thenReturn(2L);
        when(cuentaRepository.findByActiva(true)).thenReturn(List.of(ventas, gastos));
        when(cuentaRepository.findByAceptaMovimientos(true)).thenReturn(List.of(ventas, gastos));
        when(detalleRepository.findCuentasConMovimientos(inicioMes, hoy)).thenReturn(List.of(1L, 2L));
        when(cuentaRepository.findByTipo(TipoCuenta.INGRESO)).thenReturn(List.of(ventas));
        when(cuentaRepository.findByTipo(TipoCuenta.EGRESO)).thenReturn(List.of(gastos));

        lenient().when(detalleRepository.calcularSaldoCuentaPeriodoSinCierreAnual(ventas.getIdCuenta(), inicioMes, hoy))
                .thenReturn(bd("-25000.00"));
        lenient().when(detalleRepository.calcularSaldoCuentaPeriodoSinCierreAnual(gastos.getIdCuenta(), inicioMes, hoy))
                .thenReturn(bd("5000.00"));
        if (!inicioMes.equals(inicioAnio)) {
            when(detalleRepository.calcularSaldoCuentaPeriodoSinCierreAnual(ventas.getIdCuenta(), inicioAnio, hoy))
                    .thenReturn(bd("-80000.00"));
            when(detalleRepository.calcularSaldoCuentaPeriodoSinCierreAnual(gastos.getIdCuenta(), inicioAnio, hoy))
                    .thenReturn(bd("20000.00"));
        }

        Map<String, Object> stats = service.obtenerEstadisticas();

        assertThat((BigDecimal) stats.get("utilidadMes")).isEqualByComparingTo("20000.00");
        BigDecimal esperadaAnio = inicioMes.equals(inicioAnio) ? bd("20000.00") : bd("60000.00");
        assertThat((BigDecimal) stats.get("utilidadAnio")).isEqualByComparingTo(esperadaAnio);
        verify(detalleRepository, never())
                .calcularSaldoCuentaPeriodoSinCierreAnual(any(), eq(LocalDate.of(1900, 1, 1)), any());
        verify(detalleRepository, never())
                .calcularSaldoCuentaPeriodo(any(), any(), any());
    }

    @Test
    void balanceComprobacionMantieneConvencionDebeMenosHaberYHelpersDeudorAcreedor() {
        CuentaContable bancos = cuenta(1L, "1.1.02.001", "Bancos",
                TipoCuenta.ACTIVO, NaturalezaCuenta.DEUDORA);
        CuentaContable ventas = cuenta(2L, "4.1.01.001", "Ingresos por Ventas",
                TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);

        stubPeriodo(List.of(
                movimiento(bancos, bd("100000.00"), bd("0.00")),
                movimiento(ventas, bd("0.00"), bd("100000.00"))
        ), INICIO_MES, FIN_MES);

        List<SaldoCuenta> comprobacion = service.generarBalanceComprobacion(INICIO_MES, FIN_MES);

        SaldoCuenta saldoBancos = comprobacion.get(0);
        SaldoCuenta saldoVentas = comprobacion.get(1);

        // Balance de comprobación conserva debe - haber (positivo deudor, negativo acreedor)
        assertThat(saldoBancos.getSaldo()).isEqualByComparingTo("100000.00");
        assertThat(saldoBancos.getSaldoDeudor()).isEqualByComparingTo("100000.00");
        assertThat(saldoBancos.getSaldoAcreedor()).isEqualByComparingTo("0.00");

        assertThat(saldoVentas.getSaldo()).isEqualByComparingTo("-100000.00");
        assertThat(saldoVentas.getSaldoDeudor()).isEqualByComparingTo("0.00");
        assertThat(saldoVentas.getSaldoAcreedor()).isEqualByComparingTo("100000.00");

        // porNaturalezaDeSeccion mantiene getSaldoDeudor / getSaldoAcreedor consistentes con debe/haber
        SaldoCuenta ventasPorNaturaleza = SaldoCuenta.porNaturalezaDeSeccion(ventas, bd("0.00"), bd("100000.00"));
        assertThat(ventasPorNaturaleza.getSaldo()).isEqualByComparingTo("100000.00");
        assertThat(ventasPorNaturaleza.getSaldoDeudor()).isEqualByComparingTo("0.00");
        assertThat(ventasPorNaturaleza.getSaldoAcreedor()).isEqualByComparingTo("100000.00");
    }

    // ==================== HELPERS ====================

    private void stubPeriodo(List<MovimientoFixture> movimientos, LocalDate inicio, LocalDate fin) {
        Map<TipoCuenta, List<CuentaContable>> porTipo = new LinkedHashMap<>();
        for (TipoCuenta tipo : TipoCuenta.values()) {
            porTipo.put(tipo, new ArrayList<>());
        }
        List<Object[]> filasBc = new ArrayList<>();

        for (MovimientoFixture m : movimientos) {
            porTipo.get(m.cuenta.getTipo()).add(m.cuenta);
            filasBc.add(new Object[]{m.cuenta.getIdCuenta(), m.debe, m.haber});

            lenient().when(cuentaRepository.findById(m.cuenta.getIdCuenta()))
                    .thenReturn(Optional.of(m.cuenta));
            lenient().when(detalleRepository.calcularTotalDebitosCuenta(m.cuenta.getIdCuenta(), inicio, fin))
                    .thenReturn(m.debe);
            lenient().when(detalleRepository.calcularTotalCreditosCuenta(m.cuenta.getIdCuenta(), inicio, fin))
                    .thenReturn(m.haber);
            lenient().when(detalleRepository.calcularTotalDebitosCuentaSinCierreAnual(m.cuenta.getIdCuenta(), inicio, fin))
                    .thenReturn(m.debe);
            lenient().when(detalleRepository.calcularTotalCreditosCuentaSinCierreAnual(m.cuenta.getIdCuenta(), inicio, fin))
                    .thenReturn(m.haber);
            lenient().when(detalleRepository.calcularSaldoCuentaPeriodo(m.cuenta.getIdCuenta(), inicio, fin))
                    .thenReturn(m.debe.subtract(m.haber));
            lenient().when(detalleRepository.calcularSaldoCuentaPeriodoSinCierreAnual(m.cuenta.getIdCuenta(), inicio, fin))
                    .thenReturn(m.debe.subtract(m.haber));
        }

        for (TipoCuenta tipo : TipoCuenta.values()) {
            List<CuentaContable> cuentas = porTipo.get(tipo);
            lenient().when(cuentaRepository.findByTipoAndActiva(eq(tipo), eq(true))).thenReturn(cuentas);
            lenient().when(cuentaRepository.findByTipo(eq(tipo))).thenReturn(cuentas);
        }
        lenient().when(detalleRepository.obtenerBalanceComprobacion(inicio, fin)).thenReturn(filasBc);
    }

    private void stubDebitoCredito(CuentaContable cuenta, LocalDate inicio, LocalDate fin,
                                   BigDecimal debe, BigDecimal haber) {
        when(detalleRepository.calcularTotalDebitosCuenta(cuenta.getIdCuenta(), inicio, fin)).thenReturn(debe);
        when(detalleRepository.calcularTotalCreditosCuenta(cuenta.getIdCuenta(), inicio, fin)).thenReturn(haber);
    }

    private static BigDecimal saldoDe(List<SaldoCuenta> saldos, String codigo) {
        return saldos.stream()
                .filter(s -> codigo.equals(s.getCuenta().getCodigo()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No se encontró saldo para cuenta " + codigo))
                .getSaldo();
    }

    private static CuentaContable cuenta(Long id, String codigo, String nombre,
                                         TipoCuenta tipo, NaturalezaCuenta naturaleza) {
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

    private static MovimientoFixture movimiento(CuentaContable cuenta, BigDecimal debe, BigDecimal haber) {
        return new MovimientoFixture(cuenta, debe, haber);
    }

    private static BigDecimal bd(String valor) {
        return new BigDecimal(valor);
    }

    private record MovimientoFixture(CuentaContable cuenta, BigDecimal debe, BigDecimal haber) {}
}
