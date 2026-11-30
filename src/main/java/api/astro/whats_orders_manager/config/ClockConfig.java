package api.astro.whats_orders_manager.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Reloj de la aplicación como bean, para que las reglas que dependen de la hora (p. ej. los 15 minutos antes de
 * verificar un envío incierto con Hacienda, ADR-030) se prueben con un reloj fijo.
 *
 * Está en America/Costa_Rica (T-050, ADR-060): «hoy», «mes» y «vencido» son los del día de Costa Rica y salen de este
 * reloj, no del de la base de datos ni de la zona predeterminada de la JVM.
 */
@Configuration
public class ClockConfig {

    private static final Logger log = LoggerFactory.getLogger(ClockConfig.class);

    @Value("${app.clock.fixed:}")
    private String fechaFija;

    @Bean
    public Clock clock() {
        if (fechaFija != null && !fechaFija.isBlank()) {
            LocalDateTime dt = LocalDateTime.parse(fechaFija.trim());
            log.warn("Reloj fijo de aplicación activo (app.clock.fixed): {} ({})", dt, HoraFiscal.ZONA);
            return Clock.fixed(dt.atZone(HoraFiscal.ZONA).toInstant(), HoraFiscal.ZONA);
        }
        return Clock.system(HoraFiscal.ZONA);
    }
}
