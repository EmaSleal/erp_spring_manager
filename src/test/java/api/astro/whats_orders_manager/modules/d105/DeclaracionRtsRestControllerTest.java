package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.d105.controller.DeclaracionRtsRestController;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionRtsDTO;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionesRtsVistaDTO;
import api.astro.whats_orders_manager.modules.d105.service.DeclaracionRtsConflictoException;
import api.astro.whats_orders_manager.modules.d105.service.DeclaracionRtsService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-072 (criterio 9): permisos y mapa de errores de /api/d105/declaraciones. La consulta pide REPORTE_D105_VER y toda acción
 * D105_DECLARAR (403 sin él); conflicto de estado → 409, datos inválidos → 400, inexistente → 404, todos con {error, message}.
 */
@SpringJUnitWebConfig(DeclaracionRtsRestControllerTest.Config.class)
@DisplayName("T-072 — DeclaracionRtsRestController: permisos y errores")
class DeclaracionRtsRestControllerTest {

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableMethodSecurity
    static class Config {
        @Bean
        SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
            http.authorizeHttpRequests(auth -> auth.anyRequest().authenticated()).csrf(csrf -> csrf.disable());
            return http.build();
        }

        @Bean(name = "permisoService")
        PermisoService permisoService() {
            return mock(PermisoService.class);
        }

        @Bean
        DeclaracionRtsService declaracionRtsService() {
            return mock(DeclaracionRtsService.class);
        }

        @Bean
        UsuarioService usuarioService() {
            return mock(UsuarioService.class);
        }

        @Bean
        DeclaracionRtsRestController controller(DeclaracionRtsService servicio, UsuarioService usuarios, PermisoService permisos) {
            return new DeclaracionRtsRestController(servicio, usuarios, permisos);
        }
    }

    @Autowired private WebApplicationContext context;
    @Autowired private PermisoService permisos;
    @Autowired private DeclaracionRtsService servicio;
    @Autowired private UsuarioService usuarios;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        reset(permisos, servicio, usuarios);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        when(usuarios.findByEmail(anyString())).thenReturn(Optional.of(mock(Usuario.class)));
    }

    private void permiso(String usuario, String... codigos) {
        when(permisos.tienePermisoPorCodigo(eq(usuario), anyString())).thenReturn(false);
        for (String c : codigos) {
            when(permisos.tienePermisoPorCodigo(usuario, c)).thenReturn(true);
        }
    }

    private static final List<String> ACCIONES = List.of("/api/d105/declaraciones", "/api/d105/declaraciones/5/recalcular",
        "/api/d105/declaraciones/5/anular", "/api/d105/declaraciones/5/presentar", "/api/d105/declaraciones/5/pagar",
        "/api/d105/declaraciones/5/rectificar");

    @Test
    @DisplayName("toda acción sin D105_DECLARAR responde 403 y no llega al servicio, aunque tenga REPORTE_D105_VER")
    void sinDeclararEs403() throws Exception {
        permiso("lector", "REPORTE_D105_VER");
        for (String url : ACCIONES) {
            mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content("{}").with(user("lector").roles("ADMIN")))
                .andExpect(status().isForbidden());
        }
        verifyNoInteractions(servicio);
    }

    @Test
    @DisplayName("la consulta sin REPORTE_D105_VER responde 403; con él devuelve la vista y puedeDeclarar según D105_DECLARAR")
    void consulta() throws Exception {
        permiso("nadie");
        mvc.perform(get("/api/d105/declaraciones").param("anio", "2027").param("trimestre", "1").with(user("nadie").roles("ADMIN")))
            .andExpect(status().isForbidden());
        verify(servicio, never()).consultar(any(), any(), anyBoolean());

        permiso("lector", "REPORTE_D105_VER");
        when(servicio.consultar(2027, 1, false)).thenReturn(new DeclaracionesRtsVistaDTO(2027, 1, LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 3, 31), false, null, List.of(), null, null, false, null, List.of()));
        mvc.perform(get("/api/d105/declaraciones").param("anio", "2027").param("trimestre", "1").with(user("lector").roles("ADMIN")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.puedeDeclarar").value(false))
            .andExpect(jsonPath("$.desde").value("2027-01-01")).andExpect(jsonPath("$.acciones").isEmpty());

        permiso("contador", "REPORTE_D105_VER", "D105_DECLARAR");
        when(servicio.consultar(2027, 1, true)).thenReturn(new DeclaracionesRtsVistaDTO(2027, 1, LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 3, 31), true, null, List.of(), null, null, false, null, List.of("CALCULAR")));
        mvc.perform(get("/api/d105/declaraciones").param("anio", "2027").param("trimestre", "1").with(user("contador").roles("ADMIN")))
            .andExpect(jsonPath("$.puedeDeclarar").value(true)).andExpect(jsonPath("$.acciones[0]").value("CALCULAR"));
    }

    @Test
    @DisplayName("con D105_DECLARAR: calcular y rectificar responden 201; recalcular, anular, presentar y pagar 200 con la declaración")
    void accionesFelices() throws Exception {
        permiso("contador", "REPORTE_D105_VER", "D105_DECLARAR");
        DeclaracionRtsDTO dto = new DeclaracionRtsDTO(5L, "ORIGINAL", null, "CALCULADA", "1000.00", "20.00", "10.00", "30.00", null,
            null, "30.00", null, null, null, null, 10L, null, null, "COLONES", null);
        when(servicio.calcular(eq(2027), eq(1), any())).thenReturn(dto);
        when(servicio.recalcular(eq(5L), eq("Motivo de prueba"), any())).thenReturn(dto);
        when(servicio.anular(eq(5L), eq("Motivo de prueba"), any())).thenReturn(dto);
        when(servicio.presentar(eq(5L), eq("T-1"), eq(LocalDate.of(2027, 4, 10)), any())).thenReturn(dto);
        when(servicio.pagar(eq(5L), eq(LocalDate.of(2027, 4, 12)), eq("1.1.01.001"), any())).thenReturn(dto);
        when(servicio.rectificar(eq(5L), any())).thenReturn(dto);
        var u = user("contador").roles("ADMIN");
        mvc.perform(post("/api/d105/declaraciones").contentType(MediaType.APPLICATION_JSON).content("{\"anio\":2027,\"trimestre\":1}").with(u))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(5)).andExpect(jsonPath("$.cuotaTotal").value("30.00"));
        mvc.perform(post("/api/d105/declaraciones/5/recalcular").contentType(MediaType.APPLICATION_JSON)
            .content("{\"motivo\":\"Motivo de prueba\"}").with(u)).andExpect(status().isOk());
        mvc.perform(post("/api/d105/declaraciones/5/anular").contentType(MediaType.APPLICATION_JSON)
            .content("{\"motivo\":\"Motivo de prueba\"}").with(u)).andExpect(status().isOk());
        mvc.perform(post("/api/d105/declaraciones/5/presentar").contentType(MediaType.APPLICATION_JSON)
            .content("{\"numeroTribu\":\"T-1\",\"fechaPresentacion\":\"2027-04-10\"}").with(u)).andExpect(status().isOk());
        mvc.perform(post("/api/d105/declaraciones/5/pagar").contentType(MediaType.APPLICATION_JSON)
            .content("{\"fechaPago\":\"2027-04-12\",\"cuentaOrigenCodigo\":\"1.1.01.001\"}").with(u)).andExpect(status().isOk());
        mvc.perform(post("/api/d105/declaraciones/5/rectificar").contentType(MediaType.APPLICATION_JSON).content("{}").with(u))
            .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("errores: transición inválida o período cerrado → 409, datos inválidos → 400, inexistente → 404; cuerpo {error, message}")
    void mapaDeErrores() throws Exception {
        permiso("contador", "REPORTE_D105_VER", "D105_DECLARAR");
        var u = user("contador").roles("ADMIN");
        when(servicio.anular(anyLong(), anyString(), any())).thenThrow(new DeclaracionRtsConflictoException("Solo se puede anular una declaración CALCULADA"));
        mvc.perform(post("/api/d105/declaraciones/5/anular").contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"x\"}").with(u))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CONFLICTO"))
            .andExpect(jsonPath("$.message").value("Solo se puede anular una declaración CALCULADA"));
        when(servicio.rectificar(anyLong(), any())).thenThrow(
            new api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException(java.time.YearMonth.of(2027, 4)));
        mvc.perform(post("/api/d105/declaraciones/5/rectificar").contentType(MediaType.APPLICATION_JSON).content("{}").with(u))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("El periodo 04-2027 está cerrado"));
        when(servicio.presentar(anyLong(), any(), any(), any())).thenThrow(new IllegalArgumentException("Indique el número de declaración de TRIBU-CR"));
        mvc.perform(post("/api/d105/declaraciones/5/presentar").contentType(MediaType.APPLICATION_JSON).content("{}").with(u))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("VALIDACION"));
        mvc.perform(post("/api/d105/declaraciones/5/presentar").contentType(MediaType.APPLICATION_JSON)
            .content("{\"fechaPresentacion\":\"no-es-fecha\"}").with(u)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("VALIDACION"));
        when(servicio.pagar(anyLong(), any(), any(), any())).thenThrow(new NoSuchElementException("La declaración del D-105 no existe"));
        mvc.perform(post("/api/d105/declaraciones/99/pagar").contentType(MediaType.APPLICATION_JSON).content("{}").with(u))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("NO_ENCONTRADA"));
    }
}
