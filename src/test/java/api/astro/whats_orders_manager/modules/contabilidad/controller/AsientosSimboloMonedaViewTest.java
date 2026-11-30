package api.astro.whats_orders_manager.modules.contabilidad.controller;

import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.dto.AsientoContableDTO;
import api.astro.whats_orders_manager.modules.contabilidad.dto.mapper.AsientoContableMapper;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-031 (auditoría 7d #9) — los asientos muestran el símbolo de la moneda
 * funcional (el mismo mecanismo de los asientos: modelo simboloMoneda, por defecto ₡) y no un «$» fijo.
 */
@SpringJUnitWebConfig(AsientosSimboloMonedaViewTest.Config.class)
@DisplayName("AsientoContableController — símbolo de moneda funcional en las vistas de asientos")
class AsientosSimboloMonedaViewTest {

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
        AsientoContableService asientoContableService() {
            return mock(AsientoContableService.class);
        }

        @Bean
        AsientoContableMapper asientoContableMapper() {
            return mock(AsientoContableMapper.class);
        }

        @Bean
        MonedaService monedaService() {
            return mock(MonedaService.class);
        }

        @Bean
        AsientoContableController asientoContableController(AsientoContableService s, AsientoContableMapper m, MonedaService moneda) {
            return new AsientoContableController(s, m, moneda);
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
    private AsientoContableService asientoService;

    @Autowired
    private AsientoContableMapper mapper;

    @Autowired
    private MonedaService monedaService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(permisoService, asientoService, mapper, monedaService);
        when(permisoService.tienePermisoPorCodigo(anyString(), anyString())).thenReturn(true);
        // Facturación configurada en USD con símbolo «$»: la contabilidad no debe heredarlo (ADR-082 §1)
        when(monedaService.obtenerSimboloMoneda()).thenReturn("$");
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private String render(String url) throws Exception {
        return mockMvc.perform(get(url).with(user("conta")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    @DisplayName("detalle de asiento: totales con ₡ aunque facturación use «$»")
    void detalle_usaSimboloFuncional() throws Exception {
        when(asientoService.obtenerPorId(5L)).thenReturn(java.util.Optional.of(mock(AsientoContable.class)));
        when(mapper.toDTO(any(AsientoContable.class))).thenReturn(AsientoContableDTO.builder()
                .idAsiento(5L).numero("ASI-005").fecha(LocalDate.of(2026, 10, 5)).concepto("Venta")
                .tipo(TipoAsiento.MANUAL).estado(EstadoAsiento.CONTABILIZADO)
                .totalDebe(new BigDecimal("1500.50")).totalHaber(new BigDecimal("1500.50"))
                .diferencia(BigDecimal.ZERO).estaCuadrado(true)
                .puedeModificarse(false).puedeContabilizarse(false).puedeRevertirse(false).build());

        String html = render("/contabilidad/asientos/5");

        assertThat(html).contains("₡1,500.50");
        assertThat(html).doesNotContainPattern("\\$\\s*[0-9]");
    }

    @Test
    @DisplayName("listado y formulario de asientos reciben ₡ en el modelo y no muestran «$» antes de un monto")
    void listarYFormulario_usanSimboloFuncional() throws Exception {
        for (String url : List.of("/contabilidad/asientos", "/contabilidad/asientos/crear")) {
            mockMvc.perform(get(url).with(user("conta")))
                    .andExpect(status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                            .model().attribute("simboloMoneda", "₡"));
            assertThat(render(url)).as(url).doesNotContainPattern("\\$\\s*[0-9]");
        }
    }
}
