package api.astro.whats_orders_manager.modules.contabilidad.controller;

import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.service.CalculoContableService;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.shared.service.MonedaService;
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
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-031 (auditoría 7d #9) — el balance general y el estado de resultados muestran el símbolo de la moneda
 * funcional (el mismo mecanismo de los asientos: modelo simboloMoneda, por defecto ₡) y no un «$» fijo.
 */
@SpringJUnitWebConfig(ReportesSimboloMonedaViewTest.Config.class)
@DisplayName("ReporteContableController — símbolo de moneda funcional en los reportes")
class ReportesSimboloMonedaViewTest {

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
        CalculoContableService calculoContableService() {
            return mock(CalculoContableService.class);
        }

        @Bean
        MonedaService monedaService() {
            return mock(MonedaService.class);
        }

        @Bean
        ReporteContableController reporteContableController(CalculoContableService calculo, MonedaService moneda) {
            return new ReporteContableController(calculo, moneda);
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
    private CalculoContableService calculo;

    @Autowired
    private MonedaService monedaService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(permisoService, calculo, monedaService);
        when(permisoService.tienePermisoPorCodigo(anyString(), anyString())).thenReturn(true);
        // Facturación configurada en USD con símbolo «$»: la contabilidad no debe heredarlo (ADR-082 §1)
        when(monedaService.obtenerSimboloMoneda()).thenReturn("$");
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static Map<String, Object> linea(String codigo, String saldo) {
        Map<String, Object> cuenta = new HashMap<>();
        cuenta.put("codigo", codigo);
        cuenta.put("nombre", "Cuenta " + codigo);
        Map<String, Object> linea = new HashMap<>();
        linea.put("cuenta", cuenta);
        linea.put("saldo", new BigDecimal(saldo));
        return linea;
    }

    private String render(String url) throws Exception {
        return mockMvc.perform(get(url).with(user("conta")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    @DisplayName("balance general: montos con ₡, ninguno con prefijo «$»")
    void balanceGeneral_usaSimboloFuncional() throws Exception {
        Map<String, Object> balance = new HashMap<>();
        balance.put("activos", List.of(linea("1.1", "1500.50")));
        balance.put("pasivos", List.of(linea("2.1", "300.00")));
        balance.put("capital", List.of(linea("3.1", "1200.50")));
        balance.put("totalActivos", new BigDecimal("1500.50"));
        balance.put("totalPasivos", new BigDecimal("300.00"));
        balance.put("totalCapital", new BigDecimal("1200.50"));
        when(calculo.generarBalanceGeneral(any())).thenReturn(balance);

        String html = render("/contabilidad/reportes/balance-general?fecha=2026-10-31");

        assertThat(html).contains("₡1,500.50").contains("₡300.00").contains("₡1,200.50");
        assertThat(html).doesNotContainPattern("\\$\\s*[0-9]");
    }

    @Test
    @DisplayName("estado de resultados: montos con ₡, ninguno con prefijo «$»")
    void estadoResultados_usaSimboloFuncional() throws Exception {
        Map<String, Object> estado = new HashMap<>();
        estado.put("ingresos", List.of(linea("4.1", "900.00")));
        estado.put("egresos", List.of(linea("5.1", "400.00")));
        estado.put("totalIngresos", new BigDecimal("900.00"));
        estado.put("totalEgresos", new BigDecimal("400.00"));
        when(calculo.generarEstadoResultados(any(), any())).thenReturn(estado);

        String html = render("/contabilidad/reportes/estado-resultados?fechaInicio=2026-10-01&fechaFin=2026-10-31");

        assertThat(html).contains("₡900.00").contains("₡400.00").contains("₡500.00");
        assertThat(html).doesNotContainPattern("\\$\\s*[0-9]");
    }

    @Test
    @DisplayName("con facturación en USD («$») los reportes contables siguen mostrando ₡ (ADR-082 §1)")
    void facturacionEnDolares_noAfectaAlEstadoDeResultados() throws Exception {
        Map<String, Object> estado = new HashMap<>();
        estado.put("ingresos", List.of());
        estado.put("egresos", List.of());
        estado.put("totalIngresos", new BigDecimal("10.00"));
        estado.put("totalEgresos", BigDecimal.ZERO);
        when(calculo.generarEstadoResultados(any(), any())).thenReturn(estado);

        String html = render("/contabilidad/reportes/estado-resultados?fechaInicio=2026-10-01&fechaFin=2026-10-31");

        assertThat(html).contains("₡10.00").doesNotContainPattern("\\$\\s*[0-9]");
    }

    @Test
    @DisplayName("libro mayor: montos con ₡ aunque facturación use «$»")
    void libroMayor_usaSimboloFuncional() throws Exception {
        when(calculo.obtenerLibroMayor(eq(7L), any(), any())).thenReturn(List.of(
                new CalculoContableService.MovimientoCuenta(LocalDate.of(2026, 10, 5), "ASI-001", "Venta",
                        new BigDecimal("1500.50"), BigDecimal.ZERO, new BigDecimal("1500.50"))));

        String html = render("/contabilidad/reportes/libro-mayor?cuentaId=7&fechaInicio=2026-10-01&fechaFin=2026-10-31");

        assertThat(html).contains("₡1,500.50").contains("₡0.00");
        assertThat(html).doesNotContainPattern("\\$\\s*[0-9]");
    }

    @Test
    @DisplayName("balance de comprobación: montos con ₡ aunque facturación use «$»")
    void balanceComprobacion_usaSimboloFuncional() throws Exception {
        CuentaContable cuenta = new CuentaContable();
        cuenta.setCodigo("1.1");
        cuenta.setNombre("Caja");
        when(calculo.generarBalanceComprobacion(any(), any())).thenReturn(List.of(
                new CalculoContableService.SaldoCuenta(cuenta, new BigDecimal("2500.00"), new BigDecimal("500.00"))));

        String html = render("/contabilidad/reportes/balance-comprobacion?fechaInicio=2026-10-01&fechaFin=2026-10-31");

        assertThat(html).contains("₡2,500.00").contains("₡500.00").contains("₡2,000.00");
        assertThat(html).contains("data-simbolo=\"₡\"");
        assertThat(html).doesNotContainPattern("\\$\\s*[0-9]").doesNotContain("'$'");
    }

    @Test
    @DisplayName("las plantillas libro-mayor y balance-comprobacion no llevan «$» fijo")
    void plantillas_sinSimboloFijo() throws Exception {
        for (String t : List.of("libro-mayor", "balance-comprobacion")) {
            String fuente = new String(getClass().getResourceAsStream(
                    "/templates/modules/contabilidad/reportes/" + t + ".html").readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8);
            assertThat(fuente).as(t).doesNotContain("'$'").doesNotContain("$0.00");
        }
    }

    @Test
    @DisplayName("balance general: muestra resultados de ejercicios anteriores y utilidad del ejercicio en Patrimonio")
    void balanceGeneral_muestraResultadosAnterioresYUtilidadEnPatrimonio() throws Exception {
        Map<String, Object> balance = new HashMap<>();
        balance.put("activos", List.of(linea("1.1.02", "120000.00")));
        balance.put("pasivos", List.of());
        balance.put("capital", List.of());
        balance.put("totalActivos", new BigDecimal("120000.00"));
        balance.put("totalPasivos", BigDecimal.ZERO);
        balance.put("totalCapital", BigDecimal.ZERO);
        balance.put("resultadosAnterioresSinCerrar", new BigDecimal("70000.00"));
        balance.put("utilidadEjercicio", new BigDecimal("50000.00"));
        balance.put("totalPasivosCapital", new BigDecimal("120000.00"));
        when(calculo.generarBalanceGeneral(LocalDate.of(2027, 6, 30))).thenReturn(balance);

        String html = render("/contabilidad/reportes/balance-general?fecha=2027-06-30");

        assertThat(html)
                .contains("id=\"fila-resultados-anteriores\"")
                .contains("Resultados de ejercicios anteriores sin cerrar")
                .contains("₡70,000.00")
                .contains("id=\"fila-utilidad-ejercicio\"")
                .contains("Utilidad (pérdida) del ejercicio")
                .contains("₡50,000.00")
                .contains("id=\"total-patrimonio\">₡120,000.00</span>")
                .contains("id=\"ecuacion-patrimonio\">₡120,000.00</div>");
    }

    @Test
    @DisplayName("balance general: oculta la línea de ejercicios anteriores cuando su saldo es cero")
    void balanceGeneral_ocultaResultadosAnterioresCuandoEsCero() throws Exception {
        Map<String, Object> balance = new HashMap<>();
        balance.put("activos", List.of(linea("1.1.02", "120000.00")));
        balance.put("pasivos", List.of());
        balance.put("capital", List.of(linea("3.2.01", "70000.00")));
        balance.put("totalActivos", new BigDecimal("120000.00"));
        balance.put("totalPasivos", BigDecimal.ZERO);
        balance.put("totalCapital", new BigDecimal("70000.00"));
        balance.put("resultadosAnterioresSinCerrar", new BigDecimal("0.00"));
        balance.put("utilidadEjercicio", new BigDecimal("50000.00"));
        balance.put("totalPasivosCapital", new BigDecimal("120000.00"));
        when(calculo.generarBalanceGeneral(LocalDate.of(2027, 6, 30))).thenReturn(balance);

        String html = render("/contabilidad/reportes/balance-general?fecha=2027-06-30");

        assertThat(html)
                .doesNotContain("fila-resultados-anteriores")
                .doesNotContain("Resultados de ejercicios anteriores sin cerrar")
                .contains("id=\"fila-utilidad-ejercicio\"")
                .contains("Utilidad (pérdida) del ejercicio")
                .contains("₡50,000.00")
                .contains("₡70,000.00")
                .contains("id=\"total-patrimonio\">₡120,000.00</span>");
    }

    @Test
    @DisplayName("API balance general expone ambos resultados y estado de resultados mantiene contrato")
    void apiBalanceGeneralYEstadoResultados_mantienenContratoEsperado() throws Exception {
        Map<String, Object> balance = new HashMap<>();
        balance.put("totalActivos", new BigDecimal("120000.00"));
        balance.put("totalPasivos", BigDecimal.ZERO);
        balance.put("totalCapital", BigDecimal.ZERO);
        balance.put("resultadosAnterioresSinCerrar", new BigDecimal("70000.00"));
        balance.put("utilidadEjercicio", new BigDecimal("50000.00"));
        balance.put("totalPasivosCapital", new BigDecimal("120000.00"));
        when(calculo.generarBalanceGeneral(LocalDate.of(2027, 6, 30))).thenReturn(balance);

        mockMvc.perform(get("/contabilidad/reportes/api/balance-general?fecha=2027-06-30").with(user("conta")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultadosAnterioresSinCerrar").value(70000.00))
                .andExpect(jsonPath("$.utilidadEjercicio").value(50000.00))
                .andExpect(jsonPath("$.totalPasivosCapital").value(120000.00));

        Map<String, Object> estado = new HashMap<>();
        estado.put("totalIngresos", new BigDecimal("50000.00"));
        estado.put("totalEgresos", BigDecimal.ZERO);
        estado.put("utilidad", new BigDecimal("50000.00"));
        when(calculo.generarEstadoResultados(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 6, 30)))
                .thenReturn(estado);

        mockMvc.perform(get("/contabilidad/reportes/api/estado-resultados?fechaInicio=2027-01-01&fechaFin=2027-06-30")
                        .with(user("conta")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalIngresos").value(50000.00))
                .andExpect(jsonPath("$.totalEgresos").value(0))
                .andExpect(jsonPath("$.utilidad").value(50000.00));
    }
}
