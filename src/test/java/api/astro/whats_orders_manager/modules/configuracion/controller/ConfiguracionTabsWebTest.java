package api.astro.whats_orders_manager.modules.configuracion.controller;

import api.astro.whats_orders_manager.modules.configuracion.model.ConfiguracionNotificaciones;
import api.astro.whats_orders_manager.modules.configuracion.model.Empresa;
import api.astro.whats_orders_manager.modules.configuracion.service.ConfiguracionNotificacionesService;
import api.astro.whats_orders_manager.modules.configuracion.service.EmpresaService;
import api.astro.whats_orders_manager.modules.configuracion.service.UbicacionService;
import api.astro.whats_orders_manager.modules.facturacion.model.ConfiguracionFacturacion;
import api.astro.whats_orders_manager.modules.facturacion.service.ConfiguracionFacturacionService;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import api.astro.whats_orders_manager.shared.service.EmailService;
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

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-060: tabs unificados en /configuracion (Presentaciones, Régimen tributario y Tope RTS),
 * validación de ?tab=, visibilidad por permisos, subrutas compatibles y retiro del placeholder Usuarios.
 */
@SpringJUnitWebConfig(ConfiguracionTabsWebTest.Config.class)
@DisplayName("T-060 — Tabs unificados en /configuracion y subrutas compatibles")
class ConfiguracionTabsWebTest {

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
        EmpresaService empresaService() {
            return mock(EmpresaService.class);
        }

        @Bean
        ConfiguracionFacturacionService configuracionFacturacionService() {
            return mock(ConfiguracionFacturacionService.class);
        }

        @Bean
        ConfiguracionNotificacionesService configuracionNotificacionesService() {
            return mock(ConfiguracionNotificacionesService.class);
        }

        @Bean
        EmailService emailService() {
            return mock(EmailService.class);
        }

        @Bean
        UbicacionService ubicacionService() {
            return mock(UbicacionService.class);
        }

        @Bean
        UsuarioService usuarioService() {
            return mock(UsuarioService.class);
        }

        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-11-25T16:00:00Z"), ZoneId.of("America/Costa_Rica"));
        }

        @Bean
        ConfiguracionController configuracionController(
                EmpresaService empresaService,
                ConfiguracionFacturacionService facturacionService,
                ConfiguracionNotificacionesService notificacionesService,
                EmailService emailService,
                UbicacionService ubicacionService,
                UsuarioService usuarioService,
                PermisoService permisoService,
                Clock clock) {
            return new ConfiguracionController(
                    empresaService,
                    facturacionService,
                    notificacionesService,
                    emailService,
                    ubicacionService,
                    usuarioService,
                    permisoService,
                    clock,
                    Optional.empty());
        }

        @Bean
        PresentacionViewController presentacionViewController() {
            return new PresentacionViewController();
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
    @Autowired private EmpresaService empresaService;
    @Autowired private ConfiguracionFacturacionService facturacionService;
    @Autowired private ConfiguracionNotificacionesService notificacionesService;
    @Autowired private UbicacionService ubicacionService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(permisoService, empresaService, facturacionService, notificacionesService, ubicacionService);
        when(permisoService.tienePermisoPorCodigo(anyString(), anyString())).thenReturn(false);

        when(permisoService.tienePermisoPorCodigo(eq("admin"), eq("CONFIG_VER"))).thenReturn(true);
        when(permisoService.tienePermisoPorCodigo(eq("admin"), eq("REGIMEN_TRIBUTARIO_GESTIONAR"))).thenReturn(true);
        when(permisoService.tienePermisoPorCodigo(eq("admin"), eq("REGIMEN_TOPE_COMPRAS_GESTIONAR"))).thenReturn(true);

        when(permisoService.tienePermisoPorCodigo(eq("lector"), eq("CONFIG_VER"))).thenReturn(true);

        when(empresaService.getEmpresaPrincipal()).thenReturn(new Empresa());

        ConfiguracionFacturacion fact = new ConfiguracionFacturacion();
        fact.setId(1);
        fact.setSerieFactura("FA01");
        fact.setNumeroInicial(1);
        fact.setNumeroActual(1);
        fact.setFormatoNumero("{serie}-{numero}");
        when(facturacionService.getOrCreateConfiguracion()).thenReturn(fact);
        when(facturacionService.saveOrUpdate(any(ConfiguracionFacturacion.class))).thenReturn(fact);

        ConfiguracionNotificaciones notif = new ConfiguracionNotificaciones();
        notif.setIdConfiguracion(1);
        when(notificacionesService.getOrCreateConfiguracion()).thenReturn(notif);

        when(ubicacionService.obtenerProvincias()).thenReturn(List.of());

        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static void assertTabYPanelActivos(String html, String btnId, String paneId) {
        Pattern botonActivo = Pattern.compile(
                "<button[^>]*class=\"nav-link\\s+active\"[^>]*id=\"" + Pattern.quote(btnId) + "\"[^>]*aria-selected=\"true\"",
                Pattern.DOTALL);
        Pattern panelActivo = Pattern.compile(
                "<div[^>]*class=\"tab-pane\\s+fade\\s+show\\s+active\"[^>]*id=\"" + Pattern.quote(paneId) + "\"",
                Pattern.DOTALL);
        assertThat(botonActivo.matcher(html).find())
                .as("el botón %s debe estar activo", btnId)
                .isTrue();
        assertThat(panelActivo.matcher(html).find())
                .as("el panel %s debe estar activo", paneId)
                .isTrue();
    }

    @Test
    @DisplayName("GET /configuracion?tab=<tab> activa el botón y el panel correctos para los 8 tabs válidos")
    void ochoTabsValidos_activanBotonYPanel() throws Exception {
        Map<String, String[]> tabs = Map.of(
                "empresa", new String[] {"empresa-tab", "empresa"},
                "facturacion", new String[] {"facturacion-tab", "facturacion"},
                "email", new String[] {"tab-email-smtp", "content-email-smtp"},
                "parametros", new String[] {"parametros-tab", "parametros"},
                "notificaciones", new String[] {"notificaciones-tab", "notificaciones"},
                "presentaciones", new String[] {"presentaciones-tab", "presentaciones"},
                "regimen-tributario", new String[] {"regimen-tributario-tab", "regimen-tributario"},
                "tope-compras-rts", new String[] {"tope-compras-rts-tab", "tope-compras-rts"}
        );

        for (Map.Entry<String, String[]> entry : tabs.entrySet()) {
            String slug = entry.getKey();
            String btnId = entry.getValue()[0];
            String paneId = entry.getValue()[1];

            MvcResult res = mockMvc.perform(get("/configuracion").param("tab", slug)
                            .with(user("admin").roles("ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(model().attribute("activeTab", slug))
                    .andExpect(content().string(not(containsString("usuarios-tab"))))
                    .andExpect(content().string(containsString("configuracion-tabs.js")))
                    .andReturn();

            String html = res.getResponse().getContentAsString();
            assertTabYPanelActivos(html, btnId, paneId);
        }
    }

    @Test
    @DisplayName("?tab=invalido y ?tab=tope-compras-rts sin permiso caen a empresa y omiten botones/paneles restringidos")
    void tabInvalidoYSinPermiso_caenAEmpresa() throws Exception {
        MvcResult invalido = mockMvc.perform(get("/configuracion").param("tab", "invalido")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("activeTab", "empresa"))
                .andReturn();
        assertTabYPanelActivos(invalido.getResponse().getContentAsString(), "empresa-tab", "empresa");

        MvcResult sinTope = mockMvc.perform(get("/configuracion").param("tab", "tope-compras-rts")
                        .with(user("lector").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("activeTab", "empresa"))
                .andExpect(content().string(not(containsString("id=\"tope-compras-rts-tab\""))))
                .andExpect(content().string(not(containsString("id=\"tablaTope\""))))
                .andExpect(content().string(not(containsString("tope-compras-rts.js"))))
                .andExpect(content().string(not(containsString("id=\"presentaciones-tab\""))))
                .andExpect(content().string(not(containsString("id=\"tablaPresentaciones\""))))
                .andExpect(content().string(not(containsString("presentaciones.js"))))
                .andReturn();
        assertTabYPanelActivos(sinTope.getResponse().getContentAsString(), "empresa-tab", "empresa");

        mockMvc.perform(get("/configuracion").param("tab", "presentaciones")
                        .with(user("lector").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("activeTab", "empresa"));
    }

    @Test
    @DisplayName("sin ningún permiso de configuración ni régimen: GET /configuracion responde 403")
    void sinPermisos_403() throws Exception {
        mockMvc.perform(get("/configuracion").with(user("vendedor").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /configuracion?tab=regimen-tributario: admin ve form y data-puede-gestionar=true; lector ve false y sin innerHTML")
    void tabRegimenTributario_adminYLector() throws Exception {
        MvcResult adminRes = mockMvc.perform(get("/configuracion").param("tab", "regimen-tributario")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"tablaRegimen\"")))
                .andExpect(content().string(containsString("id=\"formRegimen\"")))
                .andExpect(content().string(containsString("regimen-tributario.js")))
                .andExpect(content().string(containsString("data-puede-gestionar=\"true\"")))
                .andExpect(content().string(containsString("data-hoy=\"2026-11-25\"")))
                .andExpect(content().string(containsString("data-activar-tab=\"regimen-tributario\"")))
                .andExpect(content().string(containsString("href=\"/configuracion?tab=regimen-tributario\"")))
                .andExpect(content().string(not(containsString("innerHTML"))))
                .andExpect(content().string(not(containsString("usuarios-tab"))))
                .andReturn();

        String html = adminRes.getResponse().getContentAsString();
        assertThat(html.split("id=\"toastContainer\"", -1)).hasSize(2);
        assertTabYPanelActivos(html, "regimen-tributario-tab", "regimen-tributario");

        mockMvc.perform(get("/configuracion").param("tab", "regimen-tributario")
                        .with(user("lector").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("activeTab", "regimen-tributario"))
                .andExpect(content().string(containsString("id=\"tablaRegimen\"")))
                .andExpect(content().string(containsString("data-puede-gestionar=\"false\"")))
                .andExpect(content().string(not(containsString("id=\"formRegimen\""))));
    }

    @Test
    @DisplayName("GET /configuracion?tab=tope-compras-rts con permiso incluye tablaTope, data-anio y tope-compras-rts.js")
    void tabTopeComprasRts_conPermiso() throws Exception {
        MvcResult res = mockMvc.perform(get("/configuracion").param("tab", "tope-compras-rts")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("tope-compras-rts.js")))
                .andExpect(content().string(containsString("id=\"tablaTope\"")))
                .andExpect(content().string(containsString("data-anio=\"2026\"")))
                .andReturn();
        assertTabYPanelActivos(res.getResponse().getContentAsString(), "tope-compras-rts-tab", "tope-compras-rts");
    }

    @Test
    @DisplayName("GET /configuracion?tab=presentaciones con ADMIN incluye tablaPresentaciones, modal y presentaciones.js")
    void tabPresentaciones_conAdmin() throws Exception {
        MvcResult res = mockMvc.perform(get("/configuracion").param("tab", "presentaciones")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("presentaciones.js")))
                .andExpect(content().string(containsString("id=\"tablaPresentaciones\"")))
                .andExpect(content().string(containsString("id=\"presentacionModal\"")))
                .andReturn();
        assertTabYPanelActivos(res.getResponse().getContentAsString(), "presentaciones-tab", "presentaciones");
    }

    @Test
    @DisplayName("subrutas compatibles redirigen a /configuracion?tab=... respetando permisos y flash attributes")
    void subrutasCompatibles() throws Exception {
        mockMvc.perform(get("/configuracion/presentaciones").with(user("admin").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/configuracion?tab=presentaciones"));
        mockMvc.perform(get("/configuracion/presentaciones").with(user("lector").roles("USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/configuracion/empresa").with(user("admin").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/configuracion?tab=empresa"));
        mockMvc.perform(get("/configuracion/facturacion").with(user("admin").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/configuracion?tab=facturacion"));
        mockMvc.perform(get("/configuracion/notificaciones").with(user("admin").roles("ADMIN")))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/configuracion?tab=notificaciones"));

        mockMvc.perform(post("/configuracion/facturacion/guardar")
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("serieFactura", "FA01")
                        .param("numeroInicial", "1")
                        .param("numeroActual", "1")
                        .param("moneda", "CRC")
                        .param("simboloMoneda", "₡")
                        .param("decimales", "2")
                        .param("formatoNumero", "{serie}-{numero}"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/configuracion?tab=facturacion"))
                .andExpect(flash().attributeExists("success"));
    }
}
