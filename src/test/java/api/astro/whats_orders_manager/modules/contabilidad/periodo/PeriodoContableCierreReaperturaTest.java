package api.astro.whats_orders_manager.modules.contabilidad.periodo;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.repository.CierreAnualRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PeriodoMensualDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.AccionPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableOperacionException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableFoto;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableHistorial;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.*;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableFotoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableHistorialRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.PeriodoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoNotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.repository.NotaFacturaRepository;
import api.astro.whats_orders_manager.modules.seguridad.enums.Permiso;
import api.astro.whats_orders_manager.modules.seguridad.repository.UsuarioRepository;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias de T-064 (ADR-079): modelo abierto por defecto, 5 prevalidaciones + extensibilidad,
 * foto de cierre y conciliación con totales recalculados, reapertura con motivo e historial inmutable,
 * y permisos críticos.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-064 — Cierre mensual, prevalidaciones, foto, reapertura y permisos")
class PeriodoContableCierreReaperturaTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);
    private static final Clock CLOCK_FIJO = Clock.fixed(HOY.atStartOfDay(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);

    @Mock private PeriodoContableRepository periodoRepository;
    @Mock private PeriodoContableFotoRepository fotoRepository;
    @Mock private PeriodoContableHistorialRepository historialRepository;
    @Mock private AsientoContableRepository asientoRepository;
    @Mock private DetalleAsientoRepository detalleRepository;
    @Mock private NotaFacturaRepository notaFacturaRepository;
    @Mock private CalculoContableService calculoContableService;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private UsuarioActividadService actividadService;

    private List<PrevalidacionCierre> reglas;
    private PeriodoContableService service;

    @BeforeEach
    void setUp() {
        reglas = List.of(
            new PrevalidacionMesTerminado(),
            new PrevalidacionCierreSecuencial(asientoRepository, periodoRepository),
            new PrevalidacionSinBorradores(asientoRepository),
            new PrevalidacionSinNotasEnTramite(notaFacturaRepository),
            new PrevalidacionBalanceCuadrado(detalleRepository)
        );
        service = new PeriodoContableService(
            periodoRepository, fotoRepository, historialRepository, asientoRepository, detalleRepository,
            calculoContableService, reglas, usuarioRepository, actividadService, CLOCK_FIJO);

        lenient().when(asientoRepository.findMinFechaAsiento()).thenReturn(Optional.of(LocalDate.of(2026, 11, 1)));
        lenient().when(asientoRepository.countByEstadoAndFechaBetween(eq(EstadoAsiento.BORRADOR), any(), any())).thenReturn(0L);
        lenient().when(asientoRepository.countByEstadoAndFechaBetweenAndCierreAnualIdIsNull(eq(EstadoAsiento.CONTABILIZADO), any(), any())).thenReturn(3L);
        lenient().when(notaFacturaRepository.countByEstadoAndFechaContableBetween(eq(EstadoNotaFactura.EN_TRAMITE), any(), any())).thenReturn(0L);
        lenient().when(detalleRepository.calcularTotalesPeriodoSinCierreAnual(any(), any()))
            .thenReturn(new Object[]{new BigDecimal("50000.00"), new BigDecimal("50000.00")});
        lenient().when(periodoRepository.save(any())).thenAnswer(inv -> {
            PeriodoContable p = inv.getArgument(0);
            if (p.getId() == null) p.setId(100L);
            return p;
        });
    }

    @Test
    @DisplayName("Criterio 2: un mes sin fila en periodos_contables se considera ABIERTO")
    void mesSinFila_esAbiertoPorDefecto() {
        when(periodoRepository.existsByAnioAndMesAndEstado(2026, 11, EstadoPeriodoContable.CERRADO)).thenReturn(false);
        when(periodoRepository.findByAnioOrderByMesAsc(2026)).thenReturn(List.of());
        when(periodoRepository.findFirstByEstadoOrderByAnioDescMesDesc(EstadoPeriodoContable.CERRADO))
            .thenReturn(Optional.empty());

        ValidadorPeriodoAsiento validador = new ValidadorPeriodoAsiento(periodoRepository);
        assertThat(validador.estaCerrado(YearMonth.of(2026, 11))).isFalse();

        List<PeriodoMensualDTO> meses = service.listarAnio(2026);
        assertThat(meses).hasSize(12);
        assertThat(meses).allMatch(m -> m.estado() == EstadoPeriodoContable.ABIERTO);
    }

    // ==================== CRITERIO 11: 5 PREVALIDACIONES + EXTENSIBILIDAD ====================

    @Test
    @DisplayName("Criterio 11a: falla si el mes no ha terminado (mes en curso o futuro)")
    void cerrar_mesNoTerminado_fallaConMensajeEspecifico() {
        assertThatThrownBy(() -> service.cerrarPeriodo(2026, 12, 1, "admin"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("12-2026")
            .hasMessageContaining("no ha terminado");

        assertThatThrownBy(() -> service.cerrarPeriodo(2027, 1, 1, "admin"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("01-2027")
            .hasMessageContaining("no ha terminado");
    }

    @Test
    @DisplayName("Criterio 11b: falla si hay un mes anterior con asientos sin cerrar (cierre secuencial)")
    void cerrar_mesAnteriorConAsientosAbierto_falla() {
        when(asientoRepository.findMinFechaAsiento()).thenReturn(Optional.of(LocalDate.of(2026, 10, 5)));
        when(asientoRepository.countByFechaBetween(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)))
            .thenReturn(4L);
        when(periodoRepository.existsByAnioAndMesAndEstado(2026, 10, EstadoPeriodoContable.CERRADO))
            .thenReturn(false);

        assertThatThrownBy(() -> service.cerrarPeriodo(2026, 11, 1, "admin"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("10-2026")
            .hasMessageContaining("sigue abierto");
    }

    @Test
    @DisplayName("Criterio 11c: falla si hay asientos BORRADOR en el mes")
    void cerrar_conAsientosBorrador_falla() {
        when(asientoRepository.countByEstadoAndFechaBetween(
            EstadoAsiento.BORRADOR, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
            .thenReturn(2L);

        assertThatThrownBy(() -> service.cerrarPeriodo(2026, 11, 1, "admin"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("2 asiento(s) en BORRADOR")
            .hasMessageContaining("11-2026");
    }

    @Test
    @DisplayName("Criterio 11d: falla si hay notas de crédito EN_TRAMITE con fecha contable en el mes")
    void cerrar_conNotasEnTramite_falla() {
        when(notaFacturaRepository.countByEstadoAndFechaContableBetween(
            EstadoNotaFactura.EN_TRAMITE, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
            .thenReturn(1L);

        assertThatThrownBy(() -> service.cerrarPeriodo(2026, 11, 1, "admin"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("1 nota(s) de crédito EN_TRAMITE")
            .hasMessageContaining("11-2026");
    }

    @Test
    @DisplayName("Criterio 11e: falla si el balance de comprobación del mes no cuadra")
    void cerrar_balanceDescuadrado_falla() {
        when(detalleRepository.calcularTotalesPeriodoSinCierreAnual(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
            .thenReturn(new Object[]{new BigDecimal("50000.00"), new BigDecimal("49500.00")});

        assertThatThrownBy(() -> service.cerrarPeriodo(2026, 11, 1, "admin"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("no cuadra")
            .hasMessageContaining("50000.00")
            .hasMessageContaining("49500.00");
    }

    @Test
    @DisplayName("Criterio 11f: prevalidaciones son una lista extensible de PrevalidacionCierre")
    void prevalidaciones_sonExtensibles() {
        PrevalidacionCierre reglaExtra = (ym, hoy) -> Optional.of("Regla personalizada bloqueante");
        PeriodoContableService conReglaExtra = new PeriodoContableService(
            periodoRepository, fotoRepository, historialRepository, asientoRepository, detalleRepository,
            calculoContableService, List.of(reglaExtra), usuarioRepository, actividadService, CLOCK_FIJO);

        assertThatThrownBy(() -> conReglaExtra.cerrarPeriodo(2026, 11, 1, "admin"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("Regla personalizada bloqueante");
    }

    // ==================== CRITERIO 12: FOTO E HISTORIAL AL CERRAR ====================

    @Test
    @DisplayName("Criterio 12: cerrar guarda foto por cuenta + total general e historial CIERRE, y coincide con totales recalculados")
    @SuppressWarnings("unchecked")
    void cerrar_guardaFotoEHistorialYCoincideConRecalculo() {
        CuentaContable cxc = cuenta(1L, "1.1.02.001", "CxC Clientes", TipoCuenta.ACTIVO);
        CuentaContable ventas = cuenta(2L, "4.1.01.001", "Ingresos por Ventas", TipoCuenta.INGRESO);
        List<CalculoContableService.SaldoCuenta> balance = List.of(
            new CalculoContableService.SaldoCuenta(cxc, new BigDecimal("50000.00"), BigDecimal.ZERO),
            new CalculoContableService.SaldoCuenta(ventas, BigDecimal.ZERO, new BigDecimal("50000.00"))
        );
        when(calculoContableService.generarBalanceComprobacionSinCierreAnual(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
            .thenReturn(balance);

        PeriodoContable cerrado = service.cerrarPeriodo(2026, 11, 7, "Emanuel");

        assertThat(cerrado.getEstado()).isEqualTo(EstadoPeriodoContable.CERRADO);
        assertThat(cerrado.getTotalDebeCierre()).isEqualByComparingTo("50000.00");
        assertThat(cerrado.getTotalHaberCierre()).isEqualByComparingTo("50000.00");

        ArgumentCaptor<List<PeriodoContableFoto>> fotoCaptor = ArgumentCaptor.forClass(List.class);
        verify(fotoRepository).saveAll(fotoCaptor.capture());
        List<PeriodoContableFoto> guardadas = fotoCaptor.getValue();
        assertThat(guardadas).hasSize(3); // 2 cuentas + 1 total general

        PeriodoContableFoto totalGeneral = guardadas.stream().filter(PeriodoContableFoto::isEsTotalGeneral).findFirst().orElseThrow();
        // Recálculo posterior de los saldos del balance de comprobación coincide exactamente con la foto
        BigDecimal debeRecalculado = balance.stream().map(CalculoContableService.SaldoCuenta::getDebe).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal haberRecalculado = balance.stream().map(CalculoContableService.SaldoCuenta::getHaber).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(totalGeneral.getTotalDebe()).isEqualByComparingTo(debeRecalculado);
        assertThat(totalGeneral.getTotalHaber()).isEqualByComparingTo(haberRecalculado);
        assertThat(totalGeneral.getSaldoDeudor()).isEqualByComparingTo("50000.00");
        assertThat(totalGeneral.getSaldoAcreedor()).isEqualByComparingTo("50000.00");

        ArgumentCaptor<PeriodoContableHistorial> histCaptor = ArgumentCaptor.forClass(PeriodoContableHistorial.class);
        verify(historialRepository).save(histCaptor.capture());
        PeriodoContableHistorial hist = histCaptor.getValue();
        assertThat(hist.getAccion()).isEqualTo(AccionPeriodoContable.CIERRE);
        assertThat(hist.getUsuarioNombre()).isEqualTo("Emanuel");
        assertThat(hist.getTotalDebe()).isEqualByComparingTo("50000.00");
    }

    // ==================== CRITERIO 13 Y 1: REAPERTURA E INMUTABILIDAD ====================

    @Test
    @DisplayName("Criterio 13: reabrir exige motivo de 10-300 caracteres, solo permite último mes cerrado y deja historial")
    void reabrir_validaMotivoYUltimoMesCerrado() {
        assertThatThrownBy(() -> service.reabrirPeriodo(2026, 10, "corto", 1, "Emanuel"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("10 y 300");

        assertThatThrownBy(() -> service.reabrirPeriodo(2026, 10, "x".repeat(301), 1, "Emanuel"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("10 y 300");

        PeriodoContable sep = PeriodoContable.builder().id(1L).anio(2026).mes(9).estado(EstadoPeriodoContable.CERRADO).build();
        PeriodoContable oct = PeriodoContable.builder().id(2L).anio(2026).mes(10).estado(EstadoPeriodoContable.CERRADO).build();
        when(periodoRepository.findByAnioAndMesForUpdate(2026, 9)).thenReturn(Optional.of(sep));
        when(periodoRepository.findFirstByEstadoOrderByAnioDescMesDesc(EstadoPeriodoContable.CERRADO))
            .thenReturn(Optional.of(oct));

        // Intentar reabrir setiembre cuando octubre es el último cerrado -> falla
        assertThatThrownBy(() -> service.reabrirPeriodo(2026, 9, "Ajuste solicitado por el contador", 1, "Emanuel"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("último periodo cerrado")
            .hasMessageContaining("10-2026");

        // Reabrir el último cerrado (octubre) -> éxito + historial REAPERTURA
        when(periodoRepository.findByAnioAndMesForUpdate(2026, 10)).thenReturn(Optional.of(oct));
        PeriodoContable reabierto = service.reabrirPeriodo(2026, 10, "Ajuste solicitado por el contador", 1, "Emanuel");

        assertThat(reabierto.getEstado()).isEqualTo(EstadoPeriodoContable.ABIERTO);
        assertThat(reabierto.getMotivoReapertura()).isEqualTo("Ajuste solicitado por el contador");

        ArgumentCaptor<PeriodoContableHistorial> histCaptor = ArgumentCaptor.forClass(PeriodoContableHistorial.class);
        verify(historialRepository).save(histCaptor.capture());
        assertThat(histCaptor.getValue().getAccion()).isEqualTo(AccionPeriodoContable.REAPERTURA);
        assertThat(histCaptor.getValue().getMotivo()).isEqualTo("Ajuste solicitado por el contador");
    }

    @Test
    @DisplayName("T-069 criterio 7: reabrir diciembre de N falla mientras el cierre anual de N esté VIGENTE")
    void reabrirDiciembre_conCierreAnualVigente_falla() {
        CierreAnualRepository cierreAnualRepo = mock(CierreAnualRepository.class);
        PeriodoContableService conCierreAnual = new PeriodoContableService(
            periodoRepository, fotoRepository, historialRepository, asientoRepository, detalleRepository,
            calculoContableService, reglas, usuarioRepository, actividadService, CLOCK_FIJO, cierreAnualRepo);

        PeriodoContable dic = PeriodoContable.builder().id(12L).anio(2026).mes(12).estado(EstadoPeriodoContable.CERRADO).build();
        when(periodoRepository.findByAnioAndMesForUpdate(2026, 12)).thenReturn(Optional.of(dic));
        when(periodoRepository.findFirstByEstadoOrderByAnioDescMesDesc(EstadoPeriodoContable.CERRADO))
            .thenReturn(Optional.of(dic));
        when(cierreAnualRepo.existsByAnioAndEstado(2026, EstadoCierreAnual.VIGENTE)).thenReturn(true);

        assertThatThrownBy(() -> conCierreAnual.reabrirPeriodo(2026, 12, "Ajuste tardío de diciembre", 1, "Emanuel"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("diciembre de 2026")
            .hasMessageContaining("cierre anual 2026");
    }

    @Test
    @DisplayName("Criterio 1: PeriodoContableHistorialRepository no expone métodos delete ni update")
    void historialRepository_sinMetodosDeleteNiUpdate() {
        List<String> metodos = Arrays.stream(PeriodoContableHistorialRepository.class.getMethods())
            .map(Method::getName)
            .toList();
        assertThat(metodos).noneMatch(n -> n.startsWith("delete") || n.startsWith("remove") || n.startsWith("update"));
    }

    // ==================== CRITERIO 14: PERMISOS CRÍTICOS ====================

    @Test
    @DisplayName("Criterio 14: CONTABILIDAD_PERIODO_CERRAR y CONTABILIDAD_PERIODO_REABRIR son críticos en Contabilidad")
    void permisosPeriodo_sonCriticosYDeContabilidad() {
        assertThat(Permiso.CONTABILIDAD_PERIODO_CERRAR.esCritico()).isTrue();
        assertThat(Permiso.CONTABILIDAD_PERIODO_CERRAR.getCategoria()).isEqualTo("Contabilidad");
        assertThat(Permiso.CONTABILIDAD_PERIODO_REABRIR.esCritico()).isTrue();
        assertThat(Permiso.CONTABILIDAD_PERIODO_REABRIR.getCategoria()).isEqualTo("Contabilidad");
    }

    private CuentaContable cuenta(Long id, String codigo, String nombre, TipoCuenta tipo) {
        CuentaContable c = new CuentaContable();
        c.setIdCuenta(id);
        c.setCodigo(codigo);
        c.setNombre(nombre);
        c.setTipo(tipo);
        return c;
    }
}
