package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.NaturalezaCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.controller.CierreAnualRestController;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto.CierreAnualResumenDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.model.CierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.repository.CierreAnualRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.service.CierreAnualService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.controller.PeriodoContableViewController;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.PoliticaPeriodoCerrado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableOperacionException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.repository.PeriodoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.PeriodoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.repository.UsuarioRepository;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import api.astro.whats_orders_manager.shared.service.MonedaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-069 (ADR-080 §2–5, ADR-083): precondiciones del cierre anual, asientos de utilidad/pérdida con
 * numeración por año, excepción estrecha (arquitectura y fechas), reversión, controlador y vista.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-069 — Cierre anual: precondiciones, utilidad/pérdida, excepción estrecha, reversión y UI")
class CierreAnualTest {

    private static final Clock CLOCK_2027 = Clock.fixed(
        LocalDate.of(2027, 1, 15).atStartOfDay(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);
    private static final Authentication AUTH = new TestingAuthenticationToken("admin@test.com", "x");

    @Mock private CierreAnualRepository cierreRepository;
    @Mock private PeriodoContableRepository periodoRepository;
    @Mock private AsientoContableRepository asientoRepository;
    @Mock private DetalleAsientoRepository detalleRepository;
    @Mock private CuentaContableRepository cuentaRepository;
    @Mock private ParametroContableRepository parametroRepository;
    @Mock private UsuarioActividadService actividadService;

    private ValidadorPeriodoAsiento validadorPeriodo;
    private CierreAnualService service;

    private CuentaContable ctaVentas;
    private CuentaContable ctaGastos;
    private CuentaContable cta3301;
    private CuentaContable cta3201;
    private List<AsientoContable> asientosGuardados;
    private AtomicLong seqId;

    @BeforeEach
    void setUp() {
        validadorPeriodo = new ValidadorPeriodoAsiento(periodoRepository);
        service = new CierreAnualService(
            cierreRepository, periodoRepository, asientoRepository, detalleRepository,
            cuentaRepository, parametroRepository, validadorPeriodo,
            NumeracionDocumentos.enMemoria(), actividadService, CLOCK_2027);

        ctaVentas = cuenta(1L, "4.1.01.001", "Ingresos por Ventas", TipoCuenta.INGRESO, NaturalezaCuenta.ACREEDORA);
        ctaGastos = cuenta(2L, "5.1.02.002", "Gastos Operativos", TipoCuenta.EGRESO, NaturalezaCuenta.DEUDORA);
        cta3301 = cuenta(3L, "3.3.01", "Utilidad (pérdida) del ejercicio", TipoCuenta.CAPITAL, NaturalezaCuenta.ACREEDORA);
        cta3201 = cuenta(4L, "3.2.01", "Utilidades Retenidas", TipoCuenta.CAPITAL, NaturalezaCuenta.ACREEDORA);

        asientosGuardados = new ArrayList<>();
        seqId = new AtomicLong(100L);

        lenient().when(cuentaRepository.findByTipo(TipoCuenta.INGRESO)).thenReturn(List.of(ctaVentas));
        lenient().when(cuentaRepository.findByTipo(TipoCuenta.EGRESO)).thenReturn(List.of(ctaGastos));
        lenient().when(cuentaRepository.findById(1L)).thenReturn(Optional.of(ctaVentas));
        lenient().when(cuentaRepository.findById(2L)).thenReturn(Optional.of(ctaGastos));
        lenient().when(parametroRepository.findByClave(CierreAnualService.CLAVE_RESULTADO_EJERCICIO))
            .thenReturn(Optional.of(ParametroContable.builder().clave(CierreAnualService.CLAVE_RESULTADO_EJERCICIO).cuentaContable(cta3301).build()));
        lenient().when(parametroRepository.findByClave(CierreAnualService.CLAVE_UTILIDADES_RETENIDAS))
            .thenReturn(Optional.of(ParametroContable.builder().clave(CierreAnualService.CLAVE_UTILIDADES_RETENIDAS).cuentaContable(cta3201).build()));
        lenient().when(periodoRepository.existsByAnioAndMesAndEstado(eq(2026), anyInt(), eq(EstadoPeriodoContable.CERRADO)))
            .thenReturn(true);
        lenient().when(asientoRepository.findMinFechaOperativaEnRango(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
            .thenReturn(Optional.of(LocalDate.of(2026, 10, 15)));
        lenient().when(asientoRepository.countByFechaBetweenAndCierreAnualIdIsNull(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31)))
            .thenReturn(0L);
        lenient().when(cierreRepository.save(any())).thenAnswer(inv -> {
            CierreAnual c = inv.getArgument(0);
            if (c.getId() == null) c.setId(50L);
            return c;
        });
        lenient().when(asientoRepository.save(any())).thenAnswer(inv -> {
            AsientoContable a = inv.getArgument(0);
            if (a.getIdAsiento() == null) a.setIdAsiento(seqId.incrementAndGet());
            asientosGuardados.add(a);
            return a;
        });
    }

    // ==================== CRITERIO 2: PRECONDICIONES (UNA PRUEBA POR CONDICIÓN) ====================

    @Test
    @DisplayName("Criterio 2a: falla si diciembre de N no está CERRADO")
    void cerrar_diciembreAbierto_fallaConMensajeEspecifico() {
        stubSaldos2026("-100000.00", "30000.00");
        when(periodoRepository.existsByAnioAndMesAndEstado(2026, 12, EstadoPeriodoContable.CERRADO)).thenReturn(false);

        assertThatThrownBy(() -> service.cerrar(2026, 1, "Emanuel"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("Diciembre de 2026");
    }

    @Test
    @DisplayName("Criterio 2b: falla si un mes del año desde el primer asiento está abierto")
    void cerrar_mesIntermedioAbierto_fallaConMensajeEspecifico() {
        stubSaldos2026("-100000.00", "30000.00");
        when(periodoRepository.existsByAnioAndMesAndEstado(2026, 11, EstadoPeriodoContable.CERRADO)).thenReturn(false);

        assertThatThrownBy(() -> service.cerrar(2026, 1, "Emanuel"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("11-2026")
            .hasMessageContaining("abierto");
    }

    @Test
    @DisplayName("Criterio 2c: falla si el año anterior tuvo asientos y no tiene cierre anual VIGENTE")
    void cerrar_anioAnteriorSinCierreVigente_fallaConMensajeEspecifico() {
        stubSaldos2026("-100000.00", "30000.00");
        when(cierreRepository.existsByAnioAndEstado(2026, EstadoCierreAnual.VIGENTE)).thenReturn(false);
        when(asientoRepository.countByFechaBetweenAndCierreAnualIdIsNull(LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31)))
            .thenReturn(5L);
        when(cierreRepository.existsByAnioAndEstado(2025, EstadoCierreAnual.VIGENTE)).thenReturn(false);

        assertThatThrownBy(() -> service.cerrar(2026, 1, "Emanuel"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("2025")
            .hasMessageContaining("cierre anual vigente");
    }

    @Test
    @DisplayName("Criterio 2d: falla si el año ya tiene un cierre anual VIGENTE")
    void cerrar_yaExisteCierreVigente_fallaConMensajeEspecifico() {
        stubSaldos2026("-100000.00", "30000.00");
        when(cierreRepository.existsByAnioAndEstado(2026, EstadoCierreAnual.VIGENTE)).thenReturn(true);

        assertThatThrownBy(() -> service.cerrar(2026, 1, "Emanuel"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("ya tiene un cierre anual vigente");
    }

    @Test
    @DisplayName("Criterio 2e: falla si faltan parámetros CIERRE_RESULTADO_EJERCICIO o CIERRE_UTILIDADES_RETENIDAS")
    void cerrar_sinParametros_fallaConMensajeEspecifico() {
        stubSaldos2026("-100000.00", "30000.00");
        when(parametroRepository.findByClave(CierreAnualService.CLAVE_RESULTADO_EJERCICIO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cerrar(2026, 1, "Emanuel"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("CIERRE_RESULTADO_EJERCICIO");
    }

    // ==================== CRITERIOS 3 Y 4: UTILIDAD, PÉRDIDA Y NUMERACIÓN POR AÑO ====================

    @Test
    @DisplayName("Criterios 3 y 4a: cierre con utilidad genera asiento CIERRE 31-12 (ASI-2026) y traslado 01-01 (ASI-2027)")
    void cerrar_conUtilidad_generaAsientosYTrasladoNumeradosPorAnio() {
        stubSaldos2026("-100000.00", "30000.00");

        CierreAnual cierre = service.cerrar(2026, 1, "Emanuel");

        assertThat(cierre.getEstado()).isEqualTo(EstadoCierreAnual.VIGENTE);
        assertThat(cierre.getResultadoNeto()).isEqualByComparingTo("70000.00");
        assertThat(asientosGuardados).hasSize(2);

        AsientoContable aCierre = asientosGuardados.get(0);
        assertThat(aCierre.getTipo()).isEqualTo(TipoAsiento.CIERRE);
        assertThat(aCierre.getEstado()).isEqualTo(EstadoAsiento.CONTABILIZADO);
        assertThat(aCierre.getFecha()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(aCierre.getNumero()).startsWith("ASI-2026-");
        assertThat(aCierre.getCierreAnualId()).isEqualTo(cierre.getId());
        assertThat(aCierre.estaCuadrado()).isTrue();
        assertThat(lineaDe(aCierre, "4.1.01.001").getDebe()).isEqualByComparingTo("100000.00");
        assertThat(lineaDe(aCierre, "5.1.02.002").getHaber()).isEqualByComparingTo("30000.00");
        assertThat(lineaDe(aCierre, "3.3.01").getHaber()).isEqualByComparingTo("70000.00");

        AsientoContable aTraslado = asientosGuardados.get(1);
        assertThat(aTraslado.getEstado()).isEqualTo(EstadoAsiento.CONTABILIZADO);
        assertThat(aTraslado.getFecha()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(aTraslado.getNumero()).startsWith("ASI-2027-");
        assertThat(aTraslado.getCierreAnualId()).isEqualTo(cierre.getId());
        assertThat(aTraslado.estaCuadrado()).isTrue();
        assertThat(lineaDe(aTraslado, "3.3.01").getDebe()).isEqualByComparingTo("70000.00");
        assertThat(lineaDe(aTraslado, "3.2.01").getHaber()).isEqualByComparingTo("70000.00");
    }

    @Test
    @DisplayName("Criterios 3 y 4b: cierre con pérdida debita 3.3.01 al 31-12 y traslada pérdida al debe de 3.2.01 al 01-01")
    void cerrar_conPerdida_generaDebitoA3301YTrasladoA3201() {
        stubSaldos2026("-20000.00", "50000.00");

        CierreAnual cierre = service.cerrar(2026, 1, "Emanuel");

        assertThat(cierre.getResultadoNeto()).isEqualByComparingTo("-30000.00");
        AsientoContable aCierre = asientosGuardados.get(0);
        assertThat(lineaDe(aCierre, "4.1.01.001").getDebe()).isEqualByComparingTo("20000.00");
        assertThat(lineaDe(aCierre, "5.1.02.002").getHaber()).isEqualByComparingTo("50000.00");
        assertThat(lineaDe(aCierre, "3.3.01").getDebe()).isEqualByComparingTo("30000.00");

        AsientoContable aTraslado = asientosGuardados.get(1);
        assertThat(lineaDe(aTraslado, "3.2.01").getDebe()).isEqualByComparingTo("30000.00");
        assertThat(lineaDe(aTraslado, "3.3.01").getHaber()).isEqualByComparingTo("30000.00");
    }

    // ==================== CRITERIO 5: EXCEPCIÓN ESTRECHA Y ARQUITECTURA ====================

    @Test
    @DisplayName("Criterio 5a (arquitectura): EXCEPCION_CIERRE_ANUAL solo aparece en PoliticaPeriodoCerrado, ValidadorPeriodoAsiento y CierreAnualService")
    void arquitectura_excepcionCierreAnualSoloUsadaPorCierreAnualService() throws Exception {
        Set<String> permitidos = Set.of(
            "PoliticaPeriodoCerrado.java",
            "ValidadorPeriodoAsiento.java",
            "CierreAnualService.java"
        );
        List<String> infractores = new ArrayList<>();
        try (Stream<Path> archivos = Files.walk(Path.of("src/main/java"))) {
            for (Path p : archivos.filter(f -> f.toString().endsWith(".java")).toList()) {
                String contenido = Files.readString(p);
                if (contenido.contains("EXCEPCION_CIERRE_ANUAL") && !permitidos.contains(p.getFileName().toString())) {
                    infractores.add(p.toString());
                }
            }
        }
        assertThat(infractores).as("Ninguna otra clase puede usar EXCEPCION_CIERRE_ANUAL").isEmpty();
    }

    @Test
    @DisplayName("Criterio 5b: ValidadorPeriodoAsiento solo permite fechas 31-12 o 01-01 con EXCEPCION_CIERRE_ANUAL")
    void validadorPeriodo_excepcionCierreAnualSoloAcepta3112Y0101() {
        AsientoContable a1 = new AsientoContable();
        assertThat(validadorPeriodo.aplicar(LocalDate.of(2026, 12, 31), null,
            PoliticaPeriodoCerrado.EXCEPCION_CIERRE_ANUAL, a1, "Cierre")).isEqualTo(LocalDate.of(2026, 12, 31));

        AsientoContable a2 = new AsientoContable();
        assertThat(validadorPeriodo.aplicar(LocalDate.of(2027, 1, 1), null,
            PoliticaPeriodoCerrado.EXCEPCION_CIERRE_ANUAL, a2, "Traslado")).isEqualTo(LocalDate.of(2027, 1, 1));

        assertThatThrownBy(() -> validadorPeriodo.aplicar(LocalDate.of(2026, 12, 15), null,
                PoliticaPeriodoCerrado.EXCEPCION_CIERRE_ANUAL, new AsientoContable(), "Inválido"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("31-12 o 01-01");

        assertThatThrownBy(() -> validadorPeriodo.aplicar(LocalDate.of(2027, 1, 2), null,
                PoliticaPeriodoCerrado.EXCEPCION_CIERRE_ANUAL, new AsientoContable(), "Inválido"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("31-12 o 01-01");
    }

    // ==================== CRITERIO 6: REVERSIÓN ====================

    @Test
    @DisplayName("Criterio 6: revertir exige motivo 10–300, solo permite último año cerrado y genera reversiones espejo con mismas fechas y cierre_anual_id")
    void revertir_validaMotivoYUltimoAnioYGeneraReversionesEspejo() {
        assertThatThrownBy(() -> service.revertir(2026, "corto", 1, "Emanuel"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("10 y 300");

        // Bloqueado si 2027 está vigente y se intenta revertir 2026
        CierreAnual cierre2026 = CierreAnual.builder().id(50L).anio(2026).estado(EstadoCierreAnual.VIGENTE)
            .asientoCierreId(101L).asientoTrasladoId(102L).resultadoNeto(new BigDecimal("70000.00")).build();
        CierreAnual cierre2027 = CierreAnual.builder().id(51L).anio(2027).estado(EstadoCierreAnual.VIGENTE).build();
        when(cierreRepository.findByAnioAndEstado(2026, EstadoCierreAnual.VIGENTE)).thenReturn(Optional.of(cierre2026));
        when(cierreRepository.findFirstByEstadoOrderByAnioDesc(EstadoCierreAnual.VIGENTE)).thenReturn(Optional.of(cierre2027));

        assertThatThrownBy(() -> service.revertir(2026, "Ajuste requerido por el contador", 1, "Emanuel"))
            .isInstanceOf(PeriodoContableOperacionException.class)
            .hasMessageContaining("último año cerrado (2027)");

        // Al ser 2026 el último cerrado -> revierte ambos asientos con sus mismas fechas
        when(cierreRepository.findFirstByEstadoOrderByAnioDesc(EstadoCierreAnual.VIGENTE)).thenReturn(Optional.of(cierre2026));
        AsientoContable aCierre = asientoConLineas(101L, LocalDate.of(2026, 12, 31), ctaVentas, new BigDecimal("70000.00"), cta3301);
        AsientoContable aTraslado = asientoConLineas(102L, LocalDate.of(2027, 1, 1), cta3301, new BigDecimal("70000.00"), cta3201);
        when(asientoRepository.findById(101L)).thenReturn(Optional.of(aCierre));
        when(asientoRepository.findById(102L)).thenReturn(Optional.of(aTraslado));
        when(detalleRepository.findByAsientoId(101L)).thenReturn(aCierre.getDetalles());
        when(detalleRepository.findByAsientoId(102L)).thenReturn(aTraslado.getDetalles());

        CierreAnual revertido = service.revertir(2026, "Ajuste tardío de provisión contable", 1, "Emanuel");

        assertThat(revertido.getEstado()).isEqualTo(EstadoCierreAnual.REVERTIDO);
        assertThat(revertido.getMotivoReversion()).isEqualTo("Ajuste tardío de provisión contable");
        assertThat(asientosGuardados).hasSize(2);
        assertThat(asientosGuardados.get(0).getFecha()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(asientosGuardados.get(0).getNumero()).startsWith("ASI-2026-");
        assertThat(asientosGuardados.get(0).getCierreAnualId()).isEqualTo(50L);
        assertThat(asientosGuardados.get(0).getAsientoRevertido()).isSameAs(aCierre);
        assertThat(asientosGuardados.get(1).getFecha()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(asientosGuardados.get(1).getNumero()).startsWith("ASI-2027-");
        assertThat(asientosGuardados.get(1).getCierreAnualId()).isEqualTo(50L);
        assertThat(asientosGuardados.get(1).getAsientoRevertido()).isSameAs(aTraslado);
    }

    // ==================== CRITERIO 12: CONTROLADOR Y VISTA ====================

    @Test
    @DisplayName("Criterio 12a: CierreAnualRestController expone resumen, cerrar y revertir con códigos HTTP correctos")
    void cierreAnualRestController_endpointsYErrores() throws Exception {
        CierreAnualService mockService = mock(CierreAnualService.class);
        UsuarioRepository usuarioRepo = mock(UsuarioRepository.class);
        Usuario u = new Usuario(); u.setIdUsuario(1); u.setNombre("Emanuel"); u.setEmail("admin@test.com");
        when(usuarioRepo.findByEmail("admin@test.com")).thenReturn(Optional.of(u));

        CierreAnualRestController ctrl = new CierreAnualRestController(mockService, usuarioRepo);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(ctrl).build();

        CierreAnualResumenDTO resumen = new CierreAnualResumenDTO(
            2026, false, null, null, null, true, false, List.of(), List.of(), List.of(),
            new BigDecimal("100000.00"), new BigDecimal("30000.00"), new BigDecimal("70000.00"),
            "3.3.01", "Utilidad (pérdida) del ejercicio", "3.2.01", "Utilidades Retenidas", List.of());
        when(mockService.obtenerResumen(2026)).thenReturn(resumen);
        mvc.perform(get("/api/contabilidad/cierre-anual/2026").principal(AUTH))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.anio").value(2026))
            .andExpect(jsonPath("$.data.puedeCerrar").value(true));

        CierreAnual cerrado = CierreAnual.builder().id(50L).anio(2026).estado(EstadoCierreAnual.VIGENTE)
            .resultadoNeto(new BigDecimal("70000.00")).asientoCierreId(101L).asientoTrasladoId(102L).build();
        when(mockService.cerrar(2026, 1, "Emanuel")).thenReturn(cerrado);
        mvc.perform(post("/api/contabilidad/cierre-anual/2026/cerrar").principal(AUTH))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.estado").value("VIGENTE"));

        when(mockService.revertir(2026, "corto", 1, "Emanuel"))
            .thenThrow(new IllegalArgumentException("El motivo de reversión es obligatorio y debe tener entre 10 y 300 caracteres"));
        mvc.perform(post("/api/contabilidad/cierre-anual/2026/revertir")
                .principal(AUTH)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"corto\"}"))
            .andExpect(status().isBadRequest());

        when(mockService.cerrar(2025, 1, "Emanuel"))
            .thenThrow(new PeriodoContableOperacionException("Diciembre de 2025 está abierto"));
        mvc.perform(post("/api/contabilidad/cierre-anual/2025/cerrar").principal(AUTH))
            .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Criterio 12b: vista /contabilidad/periodos carga cierreAnual en el modelo y la plantilla muestra el panel")
    void vistaPeriodos_incluyePanelCierreAnual() throws Exception {
        PeriodoContableService periodoService = mock(PeriodoContableService.class);
        CierreAnualService cierreService = mock(CierreAnualService.class);
        PermisoService permisoService = mock(PermisoService.class);
        when(periodoService.listarAnio(2026)).thenReturn(List.of());
        when(periodoService.obtenerHistorialGeneral()).thenReturn(List.of());
        CierreAnualResumenDTO resumen = new CierreAnualResumenDTO(
            2026, false, null, null, null, true, false, List.of(), List.of(), List.of(),
            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            "3.3.01", "Utilidad (pérdida) del ejercicio", "3.2.01", "Utilidades Retenidas", List.of());
        when(cierreService.obtenerResumen(2026)).thenReturn(resumen);
        when(permisoService.tienePermisoPorCodigo(anyString(), anyString())).thenReturn(true);

        PeriodoContableViewController viewCtrl = new PeriodoContableViewController(
            periodoService, permisoService, mock(MonedaService.class), CLOCK_2027, cierreService);
        Model model = new ExtendedModelMap();
        assertThat(viewCtrl.vistaPeriodos(2026, AUTH, model)).isEqualTo("modules/contabilidad/periodos");
        assertThat(model.getAttribute("cierreAnual")).isSameAs(resumen);

        String html = Files.readString(Path.of("src/main/resources/templates/modules/contabilidad/periodos.html"));
        assertThat(html)
            .contains("id=\"panelCierreAnual\"")
            .contains("id=\"cierreAnualMeses\"")
            .contains("id=\"tablaPreviewCierreAnual\"")
            .contains("id=\"btnEjecutarCierreAnual\"")
            .contains("id=\"btnRevertirCierreAnual\"")
            .contains("id=\"modalRevertirCierreAnual\"");

        String js = Files.readString(Path.of("src/main/resources/static/modules/contabilidad/js/periodos.js"));
        assertThat(js)
            .contains("/api/contabilidad/cierre-anual/")
            .contains("confirmarCierreAnual")
            .contains("confirmarReversionCierreAnual");
    }

    // ==================== HELPERS ====================

    private void stubSaldos2026(String saldoVentas, String saldoGastos) {
        LocalDate origen = LocalDate.of(1900, 1, 1);
        LocalDate fin = LocalDate.of(2026, 12, 31);
        when(detalleRepository.calcularSaldoCuentaPeriodo(1L, origen, fin)).thenReturn(new BigDecimal(saldoVentas));
        when(detalleRepository.calcularSaldoCuentaPeriodo(2L, origen, fin)).thenReturn(new BigDecimal(saldoGastos));
    }

    private static CuentaContable cuenta(Long id, String codigo, String nombre, TipoCuenta tipo, NaturalezaCuenta nat) {
        CuentaContable c = new CuentaContable();
        c.setIdCuenta(id);
        c.setCodigo(codigo);
        c.setNombre(nombre);
        c.setTipo(tipo);
        c.setNaturaleza(nat);
        c.setActiva(true);
        c.setAceptaMovimientos(true);
        return c;
    }

    private static DetalleAsiento lineaDe(AsientoContable asiento, String codigo) {
        return asiento.getDetalles().stream()
            .filter(d -> codigo.equals(d.getCuenta().getCodigo()))
            .findFirst().orElseThrow();
    }

    private static AsientoContable asientoConLineas(Long id, LocalDate fecha, CuentaContable ctaDebe, BigDecimal monto, CuentaContable ctaHaber) {
        AsientoContable a = new AsientoContable();
        a.setIdAsiento(id);
        a.setFecha(fecha);
        a.setTipo(TipoAsiento.CIERRE);
        a.setEstado(EstadoAsiento.CONTABILIZADO);
        DetalleAsiento d1 = new DetalleAsiento(); d1.setAsiento(a); d1.setCuenta(ctaDebe); d1.setDebe(monto); d1.setHaber(BigDecimal.ZERO); d1.setDescripcion("D");
        DetalleAsiento d2 = new DetalleAsiento(); d2.setAsiento(a); d2.setCuenta(ctaHaber); d2.setDebe(BigDecimal.ZERO); d2.setHaber(monto); d2.setDescripcion("H");
        a.setDetalles(List.of(d1, d2));
        return a;
    }
}
