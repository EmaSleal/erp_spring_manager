package api.astro.whats_orders_manager.modules.integraciones.gastos;

import api.astro.whats_orders_manager.modules.integraciones.gastos.model.TokenIntegracion;
import api.astro.whats_orders_manager.modules.integraciones.gastos.repository.TokenIntegracionRepository;
import api.astro.whats_orders_manager.modules.integraciones.gastos.service.TokenIntegracionService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * T-071 criterios 1-4 (ADR-077 §3, ADR-086 §3): la cadena de /api/integraciones/gastos/** autentica solo con el token Bearer
 * (hash SHA-256 en tiempo constante), sin CSRF ni sesión; 401 JSON sin detalles, 403 sin el permiso; el token no sirve en
 * otra ruta; el usuario técnico no inicia sesión web; ni el token ni su hash ni los secretos de Cloudflare llegan a los logs.
 * Mismo contexto que las demás pruebas @SpringBootTest sobre H2 (sin beans simulados).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("T-071 — seguridad del endpoint de gastos_entradas: token Bearer, sin CSRF ni sesión")
class IntegracionGastosSeguridadTest {

    private static final String URL = "/api/integraciones/gastos/compras";
    private static final String CF_SECRETO = "cf-secreto-de-prueba-9f8e7d";

    @Autowired private MockMvc mockMvc;
    @Autowired private TokenIntegracionService tokenService;
    @Autowired private TokenIntegracionRepository tokenRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private UserDetailsService userDetailsService;

    private String token;

    @BeforeEach
    void setUp() {
        token = tokenService.generar("prueba seguridad " + System.nanoTime(), null).token();
    }

    private static MockMultipartHttpServletRequestBuilder envio(String datos) {
        var b = multipart(URL);
        b.file(new MockMultipartFile("datos", "", "application/json", datos.getBytes(StandardCharsets.UTF_8)));
        return b;
    }

    @Test
    @DisplayName("sin cabecera Authorization → 401 JSON fijo, sin sesión ni cookie")
    void sinCabecera() throws Exception {
        MvcResult r = mockMvc.perform(envio("{}")).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(401);
        assertThat(r.getResponse().getContentAsString()).isEqualTo("{\"error\":\"no_autorizado\"}");
        assertThat(r.getResponse().getHeader("Set-Cookie")).isNull();
        assertThat(r.getRequest().getSession(false)).isNull();
    }

    @Test
    @DisplayName("token inválido → 401 y el log no contiene el token, su hash ni el secreto de Cloudflare")
    void tokenInvalido(CapturedOutput salida) throws Exception {
        String falso = TokenIntegracionService.PREFIJO + "tokenFalsoQueNoExiste0123456789abcdefABCDEF";
        MvcResult r = mockMvc.perform(envio("{}").header("Authorization", "Bearer " + falso)
            .header("CF-Access-Client-Id", "cf-id-de-prueba.access").header("CF-Access-Client-Secret", CF_SECRETO)).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(401);
        assertThat(r.getResponse().getContentAsString()).isEqualTo("{\"error\":\"no_autorizado\"}");
        assertThat(salida.getAll()).contains("Petición de integración rechazada (401)")
            .doesNotContain(falso, TokenIntegracionService.hashHex(falso), CF_SECRETO, token, TokenIntegracionService.hashHex(token));
    }

    @Test
    @DisplayName("token válido sin CSRF → pasa la autenticación (400 por datos inválidos), sin crear sesión; el log no tiene el token")
    void tokenValido(CapturedOutput salida) throws Exception {
        MvcResult r = mockMvc.perform(envio("{\"version\":2}").header("Authorization", "Bearer " + token)).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
        assertThat(r.getResponse().getContentAsString()).contains("version: debe ser 1");
        assertThat(r.getRequest().getSession(false)).isNull();
        assertThat(r.getResponse().getHeader("Set-Cookie")).isNull();
        assertThat(salida.getAll()).doesNotContain(token, TokenIntegracionService.hashHex(token));
    }

    @Test
    @DisplayName("token desactivado → 401")
    void tokenDesactivado() throws Exception {
        var t = tokenService.generar("para desactivar " + System.nanoTime(), null);
        tokenService.desactivar(t.id());
        assertThat(mockMvc.perform(envio("{}").header("Authorization", "Bearer " + t.token())).andReturn().getResponse().getStatus())
            .isEqualTo(401);
    }

    @Test
    @DisplayName("token válido de un usuario técnico sin el permiso → 403 JSON")
    void sinPermiso() throws Exception {
        Usuario sinRol = usuarioRepository.findByEmail("sin.permiso@erp.invalid").orElseGet(() -> {
            Usuario u = new Usuario();
            u.setNombre("técnico sin permiso");
            u.setEmail("sin.permiso@erp.invalid");
            u.setActivo(true);
            u.setBloqueado(false);
            u.setTecnico(true);
            return usuarioRepository.save(u);
        });
        String valor = TokenIntegracionService.PREFIJO + "sinPermiso" + System.nanoTime();
        tokenRepository.save(TokenIntegracion.builder().nombre("sin permiso").tokenHash(TokenIntegracionService.hashHex(valor))
            .usuarioId(sinRol.getIdUsuario()).activo(true).creadoEn(LocalDateTime.now()).build());
        MvcResult r = mockMvc.perform(envio("{}").header("Authorization", "Bearer " + valor)).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(403);
        assertThat(r.getResponse().getContentAsString()).isEqualTo("{\"error\":\"prohibido\"}");
    }

    @Test
    @DisplayName("un token de un usuario que no es técnico (p. ej. el ADMIN) → 401")
    void usuarioNoTecnico() throws Exception {
        Usuario admin = usuarioRepository.findByEmail("admin.bootstrap@example.invalid").orElseThrow();
        String valor = TokenIntegracionService.PREFIJO + "admin" + System.nanoTime();
        tokenRepository.save(TokenIntegracion.builder().nombre("admin").tokenHash(TokenIntegracionService.hashHex(valor))
            .usuarioId(admin.getIdUsuario()).activo(true).creadoEn(LocalDateTime.now()).build());
        assertThat(mockMvc.perform(envio("{}").header("Authorization", "Bearer " + valor)).andReturn().getResponse().getStatus())
            .isEqualTo(401);
    }

    @Test
    @DisplayName("el mismo token en /api/compras/contado → 401 (la cadena web no lo acepta)")
    void otraRuta() throws Exception {
        var b = multipart("/api/compras/contado");
        b.file(new MockMultipartFile("datos", "", "application/json", "{}".getBytes(StandardCharsets.UTF_8)));
        int status = mockMvc.perform(b.header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();
        assertThat(status).isIn(401, 403);
    }

    @Test
    @DisplayName("solo se guarda el hash SHA-256 (hex) del token; el usuario técnico no puede iniciar sesión web")
    void hashYUsuarioTecnico() {
        String hash = TokenIntegracionService.hashHex(token);
        assertThat(hash).hasSize(64).isNotEqualTo(token);
        assertThat(tokenRepository.findAll()).anyMatch(t -> t.getTokenHash().equals(hash))
            .noneMatch(t -> t.getTokenHash().contains(token));
        Usuario tecnico = usuarioRepository.findByEmail(TokenIntegracionService.EMAIL_USUARIO_TECNICO).orElseThrow();
        assertThat(tecnico.esTecnico()).isTrue();
        assertThat(tecnico.getPassword()).isNull();
        assertThat(tecnico.getRolEntity().getPermisos()).extracting(p -> p.getCodigo())
            .containsExactly(TokenIntegracionService.PERMISO.name());
        assertThatThrownBy(() -> userDetailsService.loadUserByUsername(TokenIntegracionService.EMAIL_USUARIO_TECNICO))
            .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    @DisplayName("administración de tokens: solo ADMIN; generar muestra el token una vez con no-store; la lista no trae token ni hash")
    void administracion() throws Exception {
        MvcResult gen = mockMvc.perform(post("/api/admin/integraciones/tokens").with(user("admin.bootstrap@example.invalid").roles("ADMIN"))
            .with(csrf()).contentType("application/json").content("{\"nombre\":\"bot casa\"}")).andReturn();
        assertThat(gen.getResponse().getStatus()).isEqualTo(200);
        assertThat(gen.getResponse().getHeader("Cache-Control")).isEqualTo("no-store");
        String nuevo = new com.fasterxml.jackson.databind.ObjectMapper().readTree(gen.getResponse().getContentAsString())
            .get("data").get("token").asText();
        assertThat(nuevo).startsWith(TokenIntegracionService.PREFIJO).hasSizeGreaterThan(40);
        assertThat(mockMvc.perform(envio("{\"version\":2}").header("Authorization", "Bearer " + nuevo)).andReturn()
            .getResponse().getStatus()).isEqualTo(400);

        String lista = mockMvc.perform(get("/api/admin/integraciones/tokens").with(user("admin.bootstrap@example.invalid").roles("ADMIN")))
            .andReturn().getResponse().getContentAsString();
        assertThat(lista).contains("bot casa").doesNotContain(nuevo, TokenIntegracionService.hashHex(nuevo), "tokenHash");

        assertThat(mockMvc.perform(post("/api/admin/integraciones/tokens").with(user("otro").roles("USER")).with(csrf())
            .contentType("application/json").content("{\"nombre\":\"x\"}")).andReturn().getResponse().getStatus()).isEqualTo(403);
    }
}
