package api.astro.whats_orders_manager.modules.integraciones.gastos.security;

import api.astro.whats_orders_manager.modules.integraciones.gastos.service.TokenIntegracionService;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/**
 * Autenticación del bot gastos_entradas (T-071, ADR-077 §3, ADR-086 §3). Solo corre en la cadena de seguridad de
 * {@code /api/integraciones/gastos/**}; no es un bean, así que Spring Boot no lo registra para otras rutas.
 *
 * <p>Sin cabecera {@code Authorization: Bearer}, con un token desconocido, inactivo o de un usuario que no es técnico: 401 con
 * cuerpo JSON fijo, sin detalles. Con token válido, la autenticación lleva como autoridad solo el permiso de la integración si
 * el usuario técnico lo tiene; si no, la regla de la cadena responde 403. Nada se guarda en la sesión (la cadena es STATELESS) y
 * el contexto se limpia al terminar. Nunca registra el token, su hash ni las cabeceras de Cloudflare.
 */
@Slf4j
public class TokenIntegracionFilter extends OncePerRequestFilter {

    static final String CUERPO_401 = "{\"error\":\"no_autorizado\"}";
    private static final String ESQUEMA = "Bearer ";

    private final TokenIntegracionService tokenService;
    private final PermisoService permisoService;

    public TokenIntegracionFilter(TokenIntegracionService tokenService, PermisoService permisoService) {
        this.tokenService = tokenService;
        this.permisoService = permisoService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<String> usuario = tokenPresentado(request).flatMap(tokenService::autenticar);
        if (usuario.isEmpty()) {
            log.warn("Petición de integración rechazada (401): {} {}", request.getMethod(), request.getRequestURI());
            noAutorizado(response);
            return;
        }
        String email = usuario.get();
        List<GrantedAuthority> autoridades = permisoService.tienePermisoPorCodigo(email, TokenIntegracionService.PERMISO.name())
            ? List.of(new SimpleGrantedAuthority(TokenIntegracionService.PERMISO.name()))
            : List.of();
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(email, null, autoridades));
        SecurityContextHolder.setContext(contexto);
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static Optional<String> tokenPresentado(HttpServletRequest request) {
        String cabecera = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (cabecera == null || !cabecera.regionMatches(true, 0, ESQUEMA, 0, ESQUEMA.length())) {
            return Optional.empty();
        }
        String token = cabecera.substring(ESQUEMA.length()).trim();
        return token.isEmpty() ? Optional.empty() : Optional.of(token);
    }

    static void noAutorizado(HttpServletResponse response) throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        response.getWriter().write(CUERPO_401);
    }
}
