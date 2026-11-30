package api.astro.whats_orders_manager.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Set;

/**
 * Reloj de la aplicación como bean, para que las reglas que dependen de la hora (p. ej. los 15 minutos antes de
 * verificar un envío incierto con Hacienda, ADR-030) se prueben con un reloj fijo.
 *
 * Está en America/Costa_Rica (T-050, ADR-060): «hoy», «mes» y «vencido» son los del día de Costa Rica y salen de este
 * reloj, no del de la base de datos ni de la zona predeterminada de la JVM.
 *
 * La propiedad {@code app.clock.fixed} solo se permite con el perfil explícito {@code smoke} o {@code test} (y nunca
 * junto a {@code prod}/{@code production}); en cualquier otro caso la aplicación falla al arrancar para evitar congelar
 * la hora fiscal en producción.
 */
@Configuration
public class ClockConfig {

    private static final Logger log = LoggerFactory.getLogger(ClockConfig.class);
    private static final Set<String> PERFILES_RELOJ_FIJO = Set.of("smoke", "test");
    private static final Set<String> PERFILES_PRODUCCION = Set.of("prod", "production");

    @Autowired(required = false)
    private Environment environment;

    @Value("${app.clock.fixed:}")
    private String fechaFija;

    @Bean
    public Clock clock() {
        if (fechaFija != null && !fechaFija.isBlank()) {
            String[] activos = environment != null ? environment.getActiveProfiles() : new String[0];
            boolean permitido = Arrays.stream(activos).anyMatch(PERFILES_RELOJ_FIJO::contains)
                && Arrays.stream(activos).noneMatch(PERFILES_PRODUCCION::contains);
            if (!permitido) {
                throw new IllegalStateException(
                    "app.clock.fixed solo se permite con el perfil smoke o test (perfiles activos: "
                        + Arrays.toString(activos) + ")");
            }
            LocalDateTime dt = LocalDateTime.parse(fechaFija.trim());
            log.warn("Reloj fijo de aplicación activo (app.clock.fixed, perfiles={}): {} ({})",
                Arrays.toString(activos), dt, HoraFiscal.ZONA);
            return Clock.fixed(dt.atZone(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);
        }
        return Clock.system(HoraFiscal.ZONA);
    }
}
