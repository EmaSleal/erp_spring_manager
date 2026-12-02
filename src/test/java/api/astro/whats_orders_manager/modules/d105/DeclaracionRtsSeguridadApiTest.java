package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.d105.controller.DeclaracionRtsRestController;
import api.astro.whats_orders_manager.modules.d105.service.DeclaracionRtsService;
import api.astro.whats_orders_manager.modules.seguridad.security.ApiSecurityErrorHandler;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-072 (criterio 21): sin sesión, /api/d105/declaraciones/** responde 401 JSON (el mismo manejador que SecurityConfig usa para
 * /api/**), y un usuario autenticado que ya no existe en la base responde 401 NO_AUTENTICADO, no 409.
 */
@WebMvcTest(DeclaracionRtsRestController.class)
@Import({DeclaracionRtsSeguridadApiTest.SeguridadConfig.class, ApiSecurityErrorHandler.class})
@DisplayName("T-072 — /api/d105/declaraciones sin sesión: 401")
class DeclaracionRtsSeguridadApiTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class SeguridadConfig {
        @Bean
        SecurityFilterChain filterChain(HttpSecurity http, ApiSecurityErrorHandler api) throws Exception {
            http.authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .exceptionHandling(e -> e.accessDeniedHandler(api).authenticationEntryPoint(api));
            return http.build();
        }
    }

    private static final List<String> POSTS = List.of("/api/d105/declaraciones", "/api/d105/declaraciones/5/recalcular",
        "/api/d105/declaraciones/5/anular", "/api/d105/declaraciones/5/presentar", "/api/d105/declaraciones/5/pagar",
        "/api/d105/declaraciones/5/rectificar");

    @MockitoBean private DeclaracionRtsService servicio;
    @MockitoBean private UsuarioService usuarioService;
    @MockitoBean private api.astro.whats_orders_manager.modules.configuracion.repository.ProvinciaCostaRicaRepository provinciaRepository;
    @MockitoBean(name = "permisoService") private PermisoService permisoService;

    @Autowired private MockMvc mvc;

    @Test
    @DisplayName("sin sesión, la consulta y cada acción responden 401 JSON y no llegan al servicio")
    void sinSesion() throws Exception {
        mvc.perform(get("/api/d105/declaraciones").param("anio", "2027").param("trimestre", "1"))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        for (String url : POSTS) {
            mvc.perform(post(url).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        }
        verifyNoInteractions(servicio);
    }

    @Test
    @DisplayName("con sesión pero sin usuario en la base, la acción responde 401 NO_AUTENTICADO (no 409)")
    void usuarioInexistente() throws Exception {
        when(permisoService.tienePermisoPorCodigo(anyString(), anyString())).thenReturn(true);
        when(usuarioService.findByEmail(anyString())).thenReturn(Optional.empty());
        mvc.perform(post("/api/d105/declaraciones").with(csrf()).with(user("fantasma").roles("ADMIN"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"anio\":2027,\"trimestre\":1}"))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error").value("NO_AUTENTICADO"));
        verifyNoInteractions(servicio);
    }
}
