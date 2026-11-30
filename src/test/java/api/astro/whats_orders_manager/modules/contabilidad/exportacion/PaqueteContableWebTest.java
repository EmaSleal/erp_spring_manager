package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.controller.ReporteContableController;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.controller.PeriodoContableViewController;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PeriodoMensualDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.PeriodoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.shared.service.MonedaService;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.thymeleaf.extras.springsecurity6.dialect.SpringSecurityDialect;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.templateresolver.SpringResourceTemplateResolver;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-068 (ADR-082 §2): descarga del paquete (.xlsx y CSV con adjunto, 400 por rango o reporte inválido, 403 sin el permiso
 * CONTABILIDAD_REPORTES) y botones «Exportar paquete» en /contabilidad/reportes y en cada mes de /contabilidad/periodos.
 */
@SpringJUnitWebConfig(PaqueteContableWebTest.Config.class)
@DisplayName("T-068 — controlador del paquete contable y botones «Exportar paquete»")
class PaqueteContableWebTest {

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
        PaqueteContableService paqueteService() {
            return mock(PaqueteContableService.class);
        }

        @Bean
        CalculoContableService calculoContableService() {
            return mock(CalculoContableService.class);
        }

        @Bean
        MonedaService monedaService() {
            return mock(MonedaService.class);
        }

        @Bean
        PeriodoContableService periodoService() {
            return mock(PeriodoContableService.class);
        }

        @Bean
        Clock clock() {
            return Clock.fixed(LocalDateTime.of(2026, 11, 29, 10, 0).atZone(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);
        }

        @Bean
        PaqueteContableController paqueteContableController(PaqueteContableService s, Clock c) {
            return new PaqueteContableController(s, c);
        }

        @Bean
        ReporteContableController reporteContableController(CalculoContableService calculo, MonedaService moneda) {
            return new ReporteContableController(calculo, moneda);
        }

        @Bean
        PeriodoContableViewController periodoViewController(PeriodoContableService s, PermisoService p, MonedaService m, Clock c) {
            return new PeriodoContableViewController(s, p, m, c);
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

    @Autowired private WebApplicationContext context;
    @Autowired private PermisoService permisoService;
    @Autowired private PaqueteContableService paqueteService;
    @Autowired private PeriodoContableService periodoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(permisoService, paqueteService, periodoService);
        when(permisoService.tienePermisoPorCodigo(anyString(), anyString())).thenReturn(true);
        when(paqueteService.armar(any(), any())).thenReturn(datosVacios());
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static PaqueteContableDatos datosVacios() {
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
        return new PaqueteContableDatos(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), 0, List.of(), List.of(),
            List.of(), resultados, balance, null, List.of());
    }

    @Test
    @DisplayName("GET /paquete devuelve el .xlsx como adjunto con el rango en el nombre y el pie del usuario y la versión")
    void descargaXlsx() throws Exception {
        MvcResult r = mockMvc.perform(get("/contabilidad/reportes/paquete").param("fechaInicio", "2026-11-01")
                .param("fechaFin", "2026-11-30").with(user("contador@test"))).andExpect(status().isOk()).andReturn();
        assertThat(r.getResponse().getContentType()).isEqualTo(PaqueteContableController.TIPO_XLSX);
        assertThat(r.getResponse().getHeader("Content-Disposition")).startsWith("attachment")
            .contains("paquete-contable-2026-11-01_2026-11-30.xlsx");
        verify(paqueteService).armar(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        try (Workbook libro = new XSSFWorkbook(new ByteArrayInputStream(r.getResponse().getContentAsByteArray()))) {
            assertThat(libro.getSheetName(0)).isEqualTo("Conciliación");
            String pie = libro.getSheetAt(0).getRow(libro.getSheetAt(0).getLastRowNum()).getCell(0).getStringCellValue();
            assertThat(pie).isEqualTo("Versión de la aplicación: desconocida");
        }
    }

    @Test
    @DisplayName("GET /paquete/csv devuelve el CSV con BOM como adjunto; reporte desconocido o rango invertido dan 400")
    void descargaCsvYValidaciones() throws Exception {
        MvcResult r = mockMvc.perform(get("/contabilidad/reportes/paquete/csv").param("reporte", "diario")
                .param("fechaInicio", "2026-11-01").param("fechaFin", "2026-11-30").with(user("contador@test")))
            .andExpect(status().isOk()).andReturn();
        byte[] cuerpo = r.getResponse().getContentAsByteArray();
        assertThat(cuerpo[0]).isEqualTo((byte) 0xEF);
        assertThat(r.getResponse().getHeader("Content-Disposition")).contains("diario-2026-11-01_2026-11-30.csv");
        for (String reporte : List.of("mayor", "comprobacion", "resultados", "balance")) {
            mockMvc.perform(get("/contabilidad/reportes/paquete/csv").param("reporte", reporte)
                .param("fechaInicio", "2026-11-01").param("fechaFin", "2026-11-30").with(user("contador@test")))
                .andExpect(status().isOk());
        }
        mockMvc.perform(get("/contabilidad/reportes/paquete/csv").param("reporte", "otro").param("fechaInicio", "2026-11-01")
            .param("fechaFin", "2026-11-30").with(user("contador@test"))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/contabilidad/reportes/paquete").param("fechaInicio", "2026-12-01").param("fechaFin", "2026-11-30")
            .with(user("contador@test"))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/contabilidad/reportes/paquete/csv").param("reporte", "iva").param("fechaInicio", "2026-11-01")
            .param("fechaFin", "2026-11-30").with(user("contador@test"))).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("sin el permiso CONTABILIDAD_REPORTES no hay descarga (403) ni se calcula nada")
    void sinPermiso() throws Exception {
        when(permisoService.tienePermisoPorCodigo(anyString(), eq("CONTABILIDAD_REPORTES"))).thenReturn(false);
        mockMvc.perform(get("/contabilidad/reportes/paquete").param("fechaInicio", "2026-11-01").param("fechaFin", "2026-11-30")
            .with(user("sin@test"))).andExpect(status().isForbidden());
        mockMvc.perform(get("/contabilidad/reportes/paquete/csv").param("reporte", "diario").param("fechaInicio", "2026-11-01")
            .param("fechaFin", "2026-11-30").with(user("sin@test"))).andExpect(status().isForbidden());
        verifyNoInteractions(paqueteService);
    }

    @Test
    @DisplayName("/contabilidad/reportes muestra «Exportar paquete» con el enlace del rango y los CSV")
    void botonEnReportes() throws Exception {
        String html = mockMvc.perform(get("/contabilidad/reportes").with(user("contador@test")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Exportar paquete").contains("id=\"lnkExportarPaquete\"")
            .contains("href=\"/contabilidad/reportes/paquete?fechaInicio=2026-").contains("/contabilidad/reportes/paquete/csv?reporte=diario");
    }

    @Test
    @DisplayName("/contabilidad/periodos muestra «Exportar paquete» en cada mes con el primer y el último día del mes")
    void botonEnPeriodos() throws Exception {
        when(periodoService.listarAnio(2026)).thenReturn(List.of(
            new PeriodoMensualDTO(null, 2026, 2, "Febrero 2026", EstadoPeriodoContable.ABIERTO, 0, 0, BigDecimal.ZERO,
                BigDecimal.ZERO, null, null, null, null, false, false),
            new PeriodoMensualDTO(null, 2026, 11, "Noviembre 2026", EstadoPeriodoContable.ABIERTO, 0, 0, BigDecimal.ZERO,
                BigDecimal.ZERO, null, null, null, null, false, false)));
        String html = mockMvc.perform(get("/contabilidad/periodos").with(user("contador@test")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Exportar paquete")
            .contains("/contabilidad/reportes/paquete?fechaInicio=2026-11-01&amp;fechaFin=2026-11-30")
            .contains("/contabilidad/reportes/paquete?fechaInicio=2026-02-01&amp;fechaFin=2026-02-28");

        when(permisoService.tienePermisoPorCodigo(anyString(), eq("CONTABILIDAD_REPORTES"))).thenReturn(false);
        String sin = mockMvc.perform(get("/contabilidad/periodos").with(user("contador@test")))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(sin).doesNotContain("btn-exportar-paquete");
    }
}
