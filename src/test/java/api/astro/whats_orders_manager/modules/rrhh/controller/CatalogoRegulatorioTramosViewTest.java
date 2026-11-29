package api.astro.whats_orders_manager.modules.rrhh.controller;

import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.rrhh.model.ParametroCCSS;
import api.astro.whats_orders_manager.modules.rrhh.model.TramoImpuestoSalario;
import api.astro.whats_orders_manager.modules.rrhh.service.ParametroCCSSService;
import api.astro.whats_orders_manager.modules.rrhh.service.ParametroNominaEmpresaService;
import api.astro.whats_orders_manager.modules.rrhh.service.SalarioMinimoService;
import api.astro.whats_orders_manager.modules.rrhh.service.TramoImpuestoSalarioService;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.thymeleaf.extras.springsecurity6.dialect.SpringSecurityDialect;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-062 (ADR-063) — /rrhh/catalogos/parametros-ccss displays a warning when income tax
 * brackets are missing for the current year or, starting December 1, for the next year.
 */
@SpringJUnitWebConfig(CatalogoRegulatorioTramosViewTest.Config.class)
@DisplayName("CatalogoRegulatorioViewController — avisos por tramos de renta faltantes (T-062)")
class CatalogoRegulatorioTramosViewTest {

    static class MutableClock extends Clock {
        private Instant instant = LocalDate.of(2026, 6, 15).atStartOfDay(HoraFiscal.ZONA).toInstant();

        void setDate(LocalDate date) {
            this.instant = date.atStartOfDay(HoraFiscal.ZONA).toInstant();
        }

        @Override
        public ZoneId getZone() {
            return HoraFiscal.ZONA;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    static class Config {

        @Bean
        SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
            http.authorizeHttpRequests(auth -> auth.anyRequest().authenticated());
            return http.build();
        }

        @Bean(name = "permisoService")
        PermisoService permisoService() {
            return mock(PermisoService.class);
        }

        @Bean
        ParametroCCSSService parametroCCSSService() {
            return mock(ParametroCCSSService.class);
        }

        @Bean
        ParametroNominaEmpresaService parametroNominaEmpresaService() {
            return mock(ParametroNominaEmpresaService.class);
        }

        @Bean
        TramoImpuestoSalarioService tramoImpuestoSalarioService() {
            return mock(TramoImpuestoSalarioService.class);
        }

        @Bean
        MutableClock mutableClock() {
            return new MutableClock();
        }

        @Bean
        CatalogoRegulatorioViewController catalogoRegulatorioViewController(
                ParametroCCSSService ccss,
                ParametroNominaEmpresaService empresa,
                TramoImpuestoSalarioService tramos,
                MutableClock clock) {
            return new CatalogoRegulatorioViewController(
                    ccss, empresa, tramos, mock(SalarioMinimoService.class), clock);
        }

        @Bean
        SpringResourceTemplateResolver templateResolver(ApplicationContext context) {
            SpringResourceTemplateResolver resolver = new SpringResourceTemplateResolver();
            resolver.setApplicationContext(context);
            resolver.setPrefix("classpath:/templates/");
            resolver.setSuffix(".html");
            resolver.setCharacterEncoding("UTF-8");
            resolver.setCacheable(false);
            return resolver;
        }

        @Bean
        SpringTemplateEngine templateEngine(SpringResourceTemplateResolver resolver) {
            SpringTemplateEngine engine = new SpringTemplateEngine();
            engine.setTemplateResolver(resolver);
            engine.addDialect(new SpringSecurityDialect());
            return engine;
        }

        @Bean
        ThymeleafViewResolver viewResolver(SpringTemplateEngine engine) {
            ThymeleafViewResolver resolver = new ThymeleafViewResolver();
            resolver.setTemplateEngine(engine);
            resolver.setCharacterEncoding("UTF-8");
            return resolver;
        }
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private PermisoService permisoService;

    @Autowired
    private ParametroCCSSService parametroCCSSService;

    @Autowired
    private ParametroNominaEmpresaService parametroNominaEmpresaService;

    @Autowired
    private TramoImpuestoSalarioService tramoImpuestoSalarioService;

    @Autowired
    private MutableClock clock;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(permisoService, parametroCCSSService, parametroNominaEmpresaService, tramoImpuestoSalarioService);
        when(permisoService.tienePermisoPorCodigo(anyString(), anyString())).thenReturn(false);
        when(permisoService.tienePermisoPorCodigo(eq("rrhh"), eq("RRHH_VER_CATALOGO_SALARIAL"))).thenReturn(true);
        when(parametroCCSSService.findVigenteByFecha(any())).thenThrow(new NoSuchElementException("sin CCSS"));
        when(parametroCCSSService.findAll()).thenReturn(List.of());
        when(parametroNominaEmpresaService.findVigenteByFecha(any())).thenThrow(new NoSuchElementException("sin empresa"));
        when(parametroNominaEmpresaService.findAll()).thenReturn(List.of());
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("current year missing on 2026-06-15 → warning for 2026, no warning for 2027")
    void sinTramosAnioActual_muestraAvisoActualYNoSiguiente() throws Exception {
        clock.setDate(LocalDate.of(2026, 6, 15));
        when(tramoImpuestoSalarioService.findByAnioVigencia(2026)).thenReturn(List.of());

        mockMvc.perform(get("/rrhh/catalogos/parametros-ccss").with(user("rrhh")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("aviso-tramos-anio-actual")))
                .andExpect(content().string(containsString(
                        "No hay tramos de impuesto al salario cargados para el año 2026")))
                .andExpect(content().string(not(containsString("aviso-tramos-anio-siguiente"))));

        verify(tramoImpuestoSalarioService, never()).findByAnioVigencia(2027);
    }

    @Test
    @DisplayName("current year present on 2026-11-30 (before Dec 1), next year missing → no warnings")
    void antesDeDiciembre_tramosActualesPresentes_sinAvisos() throws Exception {
        clock.setDate(LocalDate.of(2026, 11, 30));
        when(tramoImpuestoSalarioService.findByAnioVigencia(2026)).thenReturn(List.of(buildTramo(2026)));

        mockMvc.perform(get("/rrhh/catalogos/parametros-ccss").with(user("rrhh")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("aviso-tramos-anio-actual"))))
                .andExpect(content().string(not(containsString("aviso-tramos-anio-siguiente"))));

        verify(tramoImpuestoSalarioService, never()).findByAnioVigencia(2027);
    }

    @Test
    @DisplayName("current year present on 2026-12-01, next year missing → warning for 2027 only")
    void primeroDeDiciembre_sinTramosSiguiente_muestraAvisoSiguiente() throws Exception {
        clock.setDate(LocalDate.of(2026, 12, 1));
        when(tramoImpuestoSalarioService.findByAnioVigencia(2026)).thenReturn(List.of(buildTramo(2026)));
        when(tramoImpuestoSalarioService.findByAnioVigencia(2027)).thenReturn(List.of());

        mockMvc.perform(get("/rrhh/catalogos/parametros-ccss").with(user("rrhh")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("aviso-tramos-anio-actual"))))
                .andExpect(content().string(containsString("aviso-tramos-anio-siguiente")))
                .andExpect(content().string(containsString(
                        "No hay tramos de impuesto al salario cargados para el año 2027")));
    }

    @Test
    @DisplayName("current and next year both present on 2026-12-15 → no warnings")
    void diciembre_ambosAniosPresentes_sinAvisos() throws Exception {
        clock.setDate(LocalDate.of(2026, 12, 15));
        when(tramoImpuestoSalarioService.findByAnioVigencia(2026)).thenReturn(List.of(buildTramo(2026)));
        when(tramoImpuestoSalarioService.findByAnioVigencia(2027)).thenReturn(List.of(buildTramo(2027)));

        mockMvc.perform(get("/rrhh/catalogos/parametros-ccss").with(user("rrhh")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("aviso-tramos-anio-actual"))))
                .andExpect(content().string(not(containsString("aviso-tramos-anio-siguiente"))));
    }

    @Test
    @DisplayName("both current and next year missing on 2026-12-01 → warnings for both 2026 and 2027")
    void primeroDeDiciembre_ambosAniosFaltantes_muestraAmbosAvisos() throws Exception {
        clock.setDate(LocalDate.of(2026, 12, 1));
        when(tramoImpuestoSalarioService.findByAnioVigencia(2026)).thenReturn(List.of());
        when(tramoImpuestoSalarioService.findByAnioVigencia(2027)).thenReturn(List.of());

        mockMvc.perform(get("/rrhh/catalogos/parametros-ccss").with(user("rrhh")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("aviso-tramos-anio-actual")))
                .andExpect(content().string(containsString(
                        "No hay tramos de impuesto al salario cargados para el año 2026")))
                .andExpect(content().string(containsString("aviso-tramos-anio-siguiente")))
                .andExpect(content().string(containsString(
                        "No hay tramos de impuesto al salario cargados para el año 2027")));
    }

    @Test
    @DisplayName("tax brackets card header uses injected Clock year instead of system clock")
    void conParametroCcssYTramos_muestraAnioDelRelojEnEncabezado() throws Exception {
        clock.setDate(LocalDate.of(2028, 3, 10));
        doReturn(buildCcss()).when(parametroCCSSService).findVigenteByFecha(LocalDate.of(2028, 3, 10));
        when(tramoImpuestoSalarioService.findByAnioVigencia(2028)).thenReturn(List.of(buildTramo(2028)));

        mockMvc.perform(get("/rrhh/catalogos/parametros-ccss").with(user("rrhh")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tramos renta salarial")))
                .andExpect(content().string(containsString(">2028<")))
                .andExpect(content().string(not(containsString("aviso-tramos-anio-actual"))))
                .andExpect(content().string(not(containsString("aviso-tramos-anio-siguiente"))));
    }

    private ParametroCCSS buildCcss() {
        ParametroCCSS c = new ParametroCCSS();
        c.setPorcentajeObrero(new BigDecimal("0.1083"));
        c.setPorcentajePatronal(new BigDecimal("0.2683"));
        c.setPorcentajeSem(new BigDecimal("0.0550"));
        c.setPorcentajeIvmObrero(new BigDecimal("0.0433"));
        c.setPorcentajeBpObrero(new BigDecimal("0.0100"));
        c.setPorcentajeFcl(new BigDecimal("0.0150"));
        c.setPorcentajeRop(new BigDecimal("0.0325"));
        c.setBaseMinimaContributivaSem(new BigDecimal("350000"));
        c.setBaseMinimaContributivaIvm(new BigDecimal("330000"));
        c.setVigenciaDesde(LocalDate.of(2026, 1, 1));
        return c;
    }

    private TramoImpuestoSalario buildTramo(int anio) {
        TramoImpuestoSalario t = new TramoImpuestoSalario();
        t.setAnioVigencia(anio);
        t.setLimiteInferior(BigDecimal.ZERO);
        t.setLimiteSuperior(new BigDecimal("918000"));
        t.setPorcentaje(BigDecimal.ZERO);
        t.setCreditoPorHijo(new BigDecimal("1710"));
        t.setCreditoPorConyuge(new BigDecimal("2590"));
        return t;
    }
}
