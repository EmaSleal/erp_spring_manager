package api.astro.whats_orders_manager.modules.contabilidad.periodo;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.NaturalezaCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.model.CierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.repository.CierreAnualRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.service.CierreAnualService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.controller.PeriodoContableRestController;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PrevalidacionCierreDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.AccionPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableOperacionException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableHistorial;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionBalanceCuadrado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionCierre;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionCierreSecuencial;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionMesTerminado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionSinBorradores;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion.PrevalidacionSinNotasEnTramite;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableFotoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableHistorialRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.PeriodoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import api.astro.whats_orders_manager.modules.d105.model.EstadoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.TipoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.repository.DeclaracionRtsRepository;
import api.astro.whats_orders_manager.modules.d105.service.PrevalidacionD105Declarado;
import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.facturacion.repository.NotaFacturaRepository;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;
import api.astro.whats_orders_manager.modules.regimen.enums.Regimen;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenTributarioService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.repository.UsuarioRepository;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-073 (ADR-087 §5, criterios 1 a 4): el cierre de marzo, junio, setiembre y diciembre se bloquea sin D-105 solo si el
 * trimestre tuvo días SIMPLIFICADO; el cierre del régimen general (noviembre y diciembre de 2026, cierre anual 2026) no cambia;
 * la excepción «cerrar sin D-105» exige motivo y permiso propio y queda en el historial. El régimen es el real de
 * {@link PoliticaRegimenReporte} sobre un {@link RegimenTributarioService} simulado: GENERAL hasta 2026-12-31, SIMPLIFICADO
 * desde 2027-01-01.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-073 — Cierre trimestral con D-105: coexistencia, bloqueo y excepción auditada")
class CierreSinD105Test {

    private static final LocalDate HOY = LocalDate.of(2027, 4, 5);
    private static final Clock RELOJ = Clock.fixed(HOY.atStartOfDay(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);
    private static final LocalDate INICIO_SIMPLIFICADO = LocalDate.of(2027, 1, 1);
    private static final String MENSAJE = "Calcule y contabilice el D-105 del trimestre antes de cerrar";
    private static final Authentication AUTH = new TestingAuthenticationToken("admin@test.com", "x");

    @Mock private PeriodoContableRepository periodoRepository;
    @Mock private PeriodoContableFotoRepository fotoRepository;
    @Mock private PeriodoContableHistorialRepository historialRepository;
    @Mock private AsientoContableRepository asientoRepository;
    @Mock private DetalleAsientoRepository detalleRepository;
    @Mock private NotaFacturaRepository notaFacturaRepository;
    @Mock private CalculoContableService calculoContableService;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private UsuarioActividadService actividadService;
    @Mock private RegimenTributarioService regimenes;
    @Mock private DeclaracionRtsRepository declaraciones;
    @Mock private CierreAnualRepository cierreAnualRepository;

    private PeriodoContableService service;
    private PrevalidacionD105Declarado reglaD105;

    @BeforeEach
    void setUp() {
        lenient().when(regimenes.intervalos(any(), any(), any())).thenAnswer(inv -> {
            Regimen regimen = inv.getArgument(0);
            LocalDate desde = inv.getArgument(1);
            LocalDate hasta = inv.getArgument(2);
            LocalDate corte = INICIO_SIMPLIFICADO;
            if (regimen == Regimen.SIMPLIFICADO) {
                LocalDate d = desde.isBefore(corte) ? corte : desde;
                return d.isAfter(hasta) ? List.<RegimenTributarioService.Intervalo>of()
                    : List.of(new RegimenTributarioService.Intervalo(d, hasta));
            }
            LocalDate h = hasta.isBefore(corte) ? hasta : corte.minusDays(1);
            return h.isBefore(desde) ? List.<RegimenTributarioService.Intervalo>of()
                : List.of(new RegimenTributarioService.Intervalo(desde, h));
        });
        reglaD105 = new PrevalidacionD105Declarado(new PoliticaRegimenReporte(regimenes), declaraciones);
        List<PrevalidacionCierre> reglas = List.of(
            new PrevalidacionMesTerminado(),
            new PrevalidacionCierreSecuencial(asientoRepository, periodoRepository),
            new PrevalidacionSinBorradores(asientoRepository),
            new PrevalidacionSinNotasEnTramite(notaFacturaRepository),
            new PrevalidacionBalanceCuadrado(detalleRepository),
            reglaD105);
        service = new PeriodoContableService(periodoRepository, fotoRepository, historialRepository, asientoRepository,
            detalleRepository, calculoContableService, reglas, usuarioRepository, actividadService, RELOJ, cierreAnualRepository);

        lenient().when(asientoRepository.countByEstadoAndFechaBetween(eq(EstadoAsiento.BORRADOR), any(), any())).thenReturn(0L);
        lenient().when(detalleRepository.calcularTotalesPeriodoSinCierreAnual(any(), any()))
            .thenReturn(new Object[]{new BigDecimal("100.00"), new BigDecimal("100.00")});
        lenient().when(periodoRepository.save(any())).thenAnswer(inv -> {
            PeriodoContable p = inv.getArgument(0);
            if (p.getId() == null) {
                p.setId(100L + p.getMes());
            }
            return p;
        });
    }

    private void declaracionValida(boolean existe) {
        lenient().when(declaraciones.existsByAnioAndTrimestreAndTipoAndEstadoIn(anyInt(), anyInt(), eq(TipoDeclaracionRts.ORIGINAL),
            any())).thenReturn(existe);
    }

    // ── Criterio 1: el régimen general no cambia ─────────────────────────────

    @Test
    @DisplayName("Criterio 1: noviembre y diciembre de 2026 (tramo GENERAL hasta el 31-12-2026) se cierran sin declaración y sin consultarla")
    void generalCierraNoviembreYDiciembre() {
        PeriodoContable nov = service.cerrarPeriodo(2026, 11, 1, "Emanuel");
        PeriodoContable dic = service.cerrarPeriodo(2026, 12, 1, "Emanuel");

        assertThat(nov.getEstado()).isEqualTo(EstadoPeriodoContable.CERRADO);
        assertThat(dic.getEstado()).isEqualTo(EstadoPeriodoContable.CERRADO);
        verifyNoInteractions(declaraciones);
        ArgumentCaptor<PeriodoContableHistorial> h = ArgumentCaptor.forClass(PeriodoContableHistorial.class);
        verify(historialRepository, times(2)).save(h.capture());
        assertThat(h.getAllValues()).extracting(PeriodoContableHistorial::getAccion)
            .containsOnly(AccionPeriodoContable.CIERRE);
        assertThat(service.prevalidarCierre(2026, 12).bloqueoD105()).isFalse();
    }

    @Test
    @DisplayName("Criterio 1: el cierre anual 2026 se ejecuta tras cerrar diciembre con el tramo GENERAL, sin declaración")
    void generalCierreAnual2026() {
        service.cerrarPeriodo(2026, 11, 1, "Emanuel");
        service.cerrarPeriodo(2026, 12, 1, "Emanuel");
        verifyNoInteractions(declaraciones);

        // Cierre anual: todos los meses de 2026 cerrados (diciembre incluido), como lo dejó el cierre mensual.
        CuentaContable ventas = cuenta(1L, "4.1.01.001", TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        CuentaContable resultado = cuenta(3L, "3.3.01", TipoCuenta.CAPITAL, NaturalezaCuenta.ACREEDORA);
        CuentaContable retenidas = cuenta(4L, "3.2.01", TipoCuenta.CAPITAL, NaturalezaCuenta.ACREEDORA);
        CierreAnualRepository cierres = mock(CierreAnualRepository.class);
        CuentaContableRepository cuentas = mock(CuentaContableRepository.class);
        ParametroContableRepository parametros = mock(ParametroContableRepository.class);
        PeriodoContableRepository periodos = mock(PeriodoContableRepository.class);
        AsientoContableRepository asientos = mock(AsientoContableRepository.class);
        DetalleAsientoRepository detalles = mock(DetalleAsientoRepository.class);
        when(periodos.existsByAnioAndMesAndEstado(eq(2026), anyInt(), eq(EstadoPeriodoContable.CERRADO))).thenReturn(true);
        when(cuentas.findByTipo(TipoCuenta.INGRESO)).thenReturn(List.of(ventas));
        when(cuentas.findByTipo(TipoCuenta.EGRESO)).thenReturn(List.of());
        when(cuentas.findById(1L)).thenReturn(Optional.of(ventas));
        when(parametros.findByClave(CierreAnualService.CLAVE_RESULTADO_EJERCICIO))
            .thenReturn(Optional.of(ParametroContable.builder().clave(CierreAnualService.CLAVE_RESULTADO_EJERCICIO).cuentaContable(resultado).build()));
        when(parametros.findByClave(CierreAnualService.CLAVE_UTILIDADES_RETENIDAS))
            .thenReturn(Optional.of(ParametroContable.builder().clave(CierreAnualService.CLAVE_UTILIDADES_RETENIDAS).cuentaContable(retenidas).build()));
        when(asientos.findMinFechaOperativaEnRango(any(), any())).thenReturn(Optional.of(LocalDate.of(2026, 11, 3)));
        when(asientos.save(any())).thenAnswer(inv -> {
            var a = (api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable) inv.getArgument(0);
            if (a.getIdAsiento() == null) {
                a.setIdAsiento(500L + a.getFecha().getYear());
            }
            return a;
        });
        when(cierres.save(any())).thenAnswer(inv -> {
            CierreAnual c = inv.getArgument(0);
            c.setId(50L);
            return c;
        });
        when(detalles.calcularSaldoCuentaPeriodo(eq(1L), any(), any())).thenReturn(new BigDecimal("-1000.00"));
        CierreAnualService anual = new CierreAnualService(cierres, periodos, asientos, detalles, cuentas, parametros,
            new ValidadorPeriodoAsiento(periodos), NumeracionDocumentos.enMemoria(), actividadService,
            Clock.fixed(LocalDate.of(2027, 1, 15).atStartOfDay(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA));

        CierreAnual cierre = anual.cerrar(2026, 1, "Emanuel");

        assertThat(cierre.getEstado()).isEqualTo(EstadoCierreAnual.VIGENTE);
        verifyNoInteractions(declaraciones);
    }

    // ── Criterio 2: bloqueo ──────────────────────────────────────────────────

    @Test
    @DisplayName("Criterio 2: cerrar marzo de 2027 (SIMPLIFICADO) sin declaración se rechaza con el mensaje exacto; no guarda nada")
    void marzoSinDeclaracionSeRechaza() {
        declaracionValida(false);

        assertThatThrownBy(() -> service.cerrarPeriodo(2027, 3, 1, "Emanuel"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessage(MENSAJE)
            .satisfies(e -> assertThat(((PeriodoContableOperacionException) e).getErrores()).containsExactly(MENSAJE));
        verify(periodoRepository, never()).save(any());
        verify(historialRepository, never()).save(any());
        PrevalidacionCierreDTO pre = service.prevalidarCierre(2027, 3);
        assertThat(pre.bloqueoD105()).isTrue();
        assertThat(pre.aptoParaCerrar()).isFalse();
        assertThat(pre.bloqueantes()).containsExactly(MENSAJE);
    }

    @Test
    @DisplayName("Criterio 2: con una ORIGINAL en CALCULADA, PRESENTADA o PAGADA se cierra; ANULADA no cuenta (la consulta solo admite esos tres estados)")
    void marzoConDeclaracionValidaCierra() {
        declaracionValida(true);

        assertThat(service.cerrarPeriodo(2027, 3, 1, "Emanuel").getEstado()).isEqualTo(EstadoPeriodoContable.CERRADO);
        assertThat(service.prevalidarCierre(2027, 3).bloqueoD105()).isFalse();

        ArgumentCaptor<Set<EstadoDeclaracionRts>> estados = ArgumentCaptor.forClass(Set.class);
        verify(declaraciones, atLeastOnce()).existsByAnioAndTrimestreAndTipoAndEstadoIn(eq(2027), eq(1),
            eq(TipoDeclaracionRts.ORIGINAL), estados.capture());
        assertThat(estados.getValue()).containsExactlyInAnyOrder(EstadoDeclaracionRts.CALCULADA, EstadoDeclaracionRts.PRESENTADA,
            EstadoDeclaracionRts.PAGADA);
    }

    @Test
    @DisplayName("Criterio 2: junio, setiembre y diciembre de 2027 aplican la misma regla (trimestre 2, 3 y 4)")
    void otrosTrimestres() {
        declaracionValida(false);
        for (int mes : new int[]{6, 9, 12}) {
            assertThat(reglaD105.validar(YearMonth.of(2027, mes), HOY)).contains(MENSAJE);
        }
        verify(declaraciones).existsByAnioAndTrimestreAndTipoAndEstadoIn(eq(2027), eq(2), any(), any());
        verify(declaraciones).existsByAnioAndTrimestreAndTipoAndEstadoIn(eq(2027), eq(3), any(), any());
        verify(declaraciones).existsByAnioAndTrimestreAndTipoAndEstadoIn(eq(2027), eq(4), any(), any());
    }

    // ── Criterio 3: excepción ────────────────────────────────────────────────

    @Test
    @DisplayName("Criterio 3: la excepción exige motivo de 10 a 300 caracteres (IllegalArgumentException = 400)")
    void excepcionSinMotivo() {
        declaracionValida(false);
        for (String motivo : new String[]{null, "", "   ", "corto", "x".repeat(301)}) {
            assertThatThrownBy(() -> service.cerrarPeriodo(2027, 3, 1, "Emanuel", true, motivo))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("10 y 300");
        }
        verify(periodoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Criterio 3: con motivo cierra marzo sin D-105 y el historial guarda CIERRE_SIN_D105 con usuario, fecha y motivo; se audita")
    void excepcionConMotivoCierraYAudita() {
        declaracionValida(false);

        PeriodoContable marzo = service.cerrarPeriodo(2027, 3, 7, "Emanuel", true, "  Trimestre sin compras del RTS  ");

        assertThat(marzo.getEstado()).isEqualTo(EstadoPeriodoContable.CERRADO);
        ArgumentCaptor<PeriodoContableHistorial> h = ArgumentCaptor.forClass(PeriodoContableHistorial.class);
        verify(historialRepository).save(h.capture());
        assertThat(h.getValue().getAccion()).isEqualTo(AccionPeriodoContable.CIERRE_SIN_D105);
        assertThat(h.getValue().getUsuarioId()).isEqualTo(7);
        assertThat(h.getValue().getUsuarioNombre()).isEqualTo("Emanuel");
        assertThat(h.getValue().getFechaHora().toLocalDate()).isEqualTo(HOY);
        assertThat(h.getValue().getMotivo()).isEqualTo("Trimestre sin compras del RTS");
        verify(actividadService).registrarActividad(eq(7), eq("CIERRE_PERIODO_SIN_D105"),
            org.mockito.ArgumentMatchers.contains("Trimestre sin compras del RTS"), eq("PERIODO_CONTABLE"), any());
    }

    @Test
    @DisplayName("Criterio 3: la excepción no aplica si el D-105 no bloquea (declaración válida, mes intermedio o régimen general): 400")
    void excepcionNoAplicaSiNoBloquea() {
        declaracionValida(true);
        assertThatThrownBy(() -> service.cerrarPeriodo(2027, 3, 1, "Emanuel", true, "Motivo suficientemente largo"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("La excepción solo aplica cuando el D-105 bloquea el cierre");
        assertThatThrownBy(() -> service.cerrarPeriodo(2027, 2, 1, "Emanuel", true, "Motivo suficientemente largo"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("solo aplica");
        assertThatThrownBy(() -> service.cerrarPeriodo(2026, 12, 1, "Emanuel", true, "Motivo suficientemente largo"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("solo aplica");
        verify(historialRepository, never()).save(any());
    }

    @Test
    @DisplayName("Criterio 3: la excepción solo omite el D-105; las demás prevalidaciones (asientos en borrador) siguen bloqueando")
    void excepcionNoOmiteLasDemasReglas() {
        declaracionValida(false);
        when(asientoRepository.countByEstadoAndFechaBetween(eq(EstadoAsiento.BORRADOR), any(), any())).thenReturn(2L);

        assertThatThrownBy(() -> service.cerrarPeriodo(2027, 3, 1, "Emanuel", true, "Motivo suficientemente largo"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .satisfies(e -> assertThat(((PeriodoContableOperacionException) e).getErrores())
                .hasSize(1).first().asString().contains("BORRADOR").doesNotContain("D-105"));
    }

    // ── Criterio 4: otros meses y reapertura ─────────────────────────────────

    @Test
    @DisplayName("Criterio 4: enero, febrero, abril y mayo de 2027 se cierran sin consultar la declaración; reabrir marzo no se ve afectado")
    void otrosMesesYReapertura() {
        declaracionValida(false);
        for (int mes : new int[]{1, 2, 4, 5}) {
            assertThat(reglaD105.validar(YearMonth.of(2027, mes), HOY)).isEmpty();
        }
        verifyNoInteractions(declaraciones);

        PeriodoContable marzo = PeriodoContable.builder().id(3L).anio(2027).mes(3).estado(EstadoPeriodoContable.CERRADO).build();
        when(periodoRepository.findByAnioAndMesForUpdate(2027, 3)).thenReturn(Optional.of(marzo));
        when(periodoRepository.findFirstByEstadoOrderByAnioDescMesDesc(EstadoPeriodoContable.CERRADO)).thenReturn(Optional.of(marzo));
        PeriodoContable reabierto = service.reabrirPeriodo(2027, 3, "Se corrige un asiento de marzo", 1, "Emanuel");
        assertThat(reabierto.getEstado()).isEqualTo(EstadoPeriodoContable.ABIERTO);
        verifyNoInteractions(declaraciones);
    }

    // ── Controlador: 403 sin permiso, cuerpo opcional, bandera de prevalidación ──

    @Test
    @DisplayName("Criterio 3 (HTTP): sin permiso de excepción 403 y no cierra; con permiso y motivo pasa el motivo; sin cuerpo cierra como antes; motivo ausente 400")
    void controlador() throws Exception {
        PeriodoContableService servicio = mock(PeriodoContableService.class);
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        PermisoService permisos = mock(PermisoService.class);
        Usuario u = new Usuario();
        u.setIdUsuario(1);
        u.setNombre("Emanuel");
        when(usuarios.findByEmail("admin@test.com")).thenReturn(Optional.of(u));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new PeriodoContableRestController(servicio, usuarios, RELOJ, permisos)).build();
        PeriodoContable cerrado = PeriodoContable.builder().id(3L).anio(2027).mes(3).estado(EstadoPeriodoContable.CERRADO).build();

        // Sin permiso: 403, el servicio no se toca.
        mvc.perform(post("/api/contabilidad/periodos/2027/3/cerrar").principal(AUTH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sinD105\":true,\"motivo\":\"Trimestre sin compras del RTS\"}"))
            .andExpect(status().isForbidden());
        verifyNoInteractions(servicio);

        // Con permiso y motivo.
        when(permisos.tienePermisoPorCodigo("admin@test.com", "CONTABILIDAD_PERIODO_CERRAR_SIN_D105")).thenReturn(true);
        when(servicio.cerrarPeriodo(2027, 3, 1, "Emanuel", true, "Trimestre sin compras del RTS")).thenReturn(cerrado);
        mvc.perform(post("/api/contabilidad/periodos/2027/3/cerrar").principal(AUTH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sinD105\":true,\"motivo\":\"Trimestre sin compras del RTS\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.estado").value("CERRADO"));

        // Sin motivo: el servicio rechaza con 400.
        when(servicio.cerrarPeriodo(2027, 3, 1, "Emanuel", true, null))
            .thenThrow(new IllegalArgumentException("El motivo para cerrar sin D-105 es obligatorio y debe tener entre 10 y 300 caracteres"));
        mvc.perform(post("/api/contabilidad/periodos/2027/3/cerrar").principal(AUTH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sinD105\":true}"))
            .andExpect(status().isBadRequest());

        // Sin cuerpo (o sinD105 falso): cierre normal de cuatro argumentos; el bloqueo es 409 con el mensaje.
        when(servicio.cerrarPeriodo(2027, 3, 1, "Emanuel"))
            .thenThrow(new PeriodoContableOperacionException(MENSAJE));
        mvc.perform(post("/api/contabilidad/periodos/2027/3/cerrar").principal(AUTH))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(MENSAJE));
        mvc.perform(post("/api/contabilidad/periodos/2027/3/cerrar").principal(AUTH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sinD105\":false,\"motivo\":\"ignorado\"}"))
            .andExpect(status().isConflict());

        // Prevalidación: la bandera del permiso se completa en el controlador.
        when(servicio.prevalidarCierre(2027, 3)).thenReturn(new PrevalidacionCierreDTO(2027, 3, "03-2027", false, List.of(MENSAJE),
            0, BigDecimal.ZERO, BigDecimal.ZERO, true, false));
        mvc.perform(get("/api/contabilidad/periodos/2027/3/prevalidacion").principal(AUTH))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.bloqueoD105").value(true))
            .andExpect(jsonPath("$.data.puedeCerrarSinD105").value(true));
        when(permisos.tienePermisoPorCodigo("admin@test.com", "CONTABILIDAD_PERIODO_CERRAR_SIN_D105")).thenReturn(false);
        mvc.perform(get("/api/contabilidad/periodos/2027/3/prevalidacion").principal(AUTH))
            .andExpect(jsonPath("$.data.puedeCerrarSinD105").value(false));
    }

    private static CuentaContable cuenta(Long id, String codigo, TipoCuenta tipo, NaturalezaCuenta naturaleza) {
        CuentaContable c = new CuentaContable();
        c.setIdCuenta(id);
        c.setCodigo(codigo);
        c.setNombre("Cuenta " + codigo);
        c.setTipo(tipo);
        c.setNaturaleza(naturaleza);
        c.setActiva(true);
        c.setAceptaMovimientos(true);
        return c;
    }
}
