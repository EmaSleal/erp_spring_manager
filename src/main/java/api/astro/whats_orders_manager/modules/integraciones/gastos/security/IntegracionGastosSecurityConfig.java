package api.astro.whats_orders_manager.modules.integraciones.gastos.security;

import api.astro.whats_orders_manager.modules.integraciones.gastos.service.TokenIntegracionService;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.context.NullSecurityContextRepository;

import java.nio.charset.StandardCharsets;

/**
 * Cadena de seguridad propia de {@code /api/integraciones/gastos/**} (T-071, ADR-077 §3, ADR-086). Va antes que la cadena web
 * ({@code @Order(1)}): solo acepta el token Bearer de integración, sin CSRF (no hay cookies ni sesión), sin sesión
 * (STATELESS, sin repositorio de contexto), sin formulario de login, remember-me ni logout. La cadena web no conoce el token,
 * así que ninguna otra ruta lo acepta. 401 y 403 en JSON con cuerpo fijo.
 */
@Configuration
public class IntegracionGastosSecurityConfig {

    public static final String RUTAS = "/api/integraciones/gastos/**";
    static final String CUERPO_403 = "{\"error\":\"prohibido\"}";

    @Bean
    @Order(1)
    public SecurityFilterChain integracionGastosFilterChain(HttpSecurity http, TokenIntegracionService tokenService,
                                                            PermisoService permisoService) throws Exception {
        http
            .securityMatcher(RUTAS)
            .authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority(TokenIntegracionService.PERMISO.name()))
            .csrf(AbstractHttpConfigurer::disable)
            .cors(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .rememberMe(AbstractHttpConfigurer::disable)
            .requestCache(AbstractHttpConfigurer::disable)
            .anonymous(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .securityContext(c -> c.securityContextRepository(new NullSecurityContextRepository()))
            .addFilterBefore(new TokenIntegracionFilter(tokenService, permisoService), AnonymousAuthenticationFilter.class)
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> TokenIntegracionFilter.noAutorizado(res))
                .accessDeniedHandler((req, res, ex) -> {
                    if (res.isCommitted()) {
                        return;
                    }
                    res.setStatus(HttpStatus.FORBIDDEN.value());
                    res.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    res.getWriter().write(CUERPO_403);
                }));
        return http.build();
    }
}
