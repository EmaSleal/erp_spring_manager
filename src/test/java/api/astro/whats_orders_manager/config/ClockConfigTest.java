package api.astro.whats_orders_manager.config;

import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class ClockConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(ClockConfig.class);

    @ParameterizedTest
    @ValueSource(strings = {"smoke", "test"})
    @DisplayName("Con perfil smoke o test y app.clock.fixed, crea Clock.fixed en America/Costa_Rica")
    void conPerfilDePruebaYPropiedad_creaClockFixedEnCostaRica(String perfil) {
        Instant esperado = LocalDateTime.of(2027, 1, 15, 12, 0).atZone(HoraFiscal.ZONA).toInstant();

        contextRunner
            .withPropertyValues(
                "spring.profiles.active=" + perfil,
                "app.clock.fixed=2027-01-15T12:00:00"
            )
            .run(context -> {
                assertThat(context).hasNotFailed();
                Clock clock = context.getBean(Clock.class);
                assertThat(clock).isEqualTo(Clock.fixed(esperado, HoraFiscal.ZONA));
                assertThat(clock.getZone()).isEqualTo(HoraFiscal.ZONA);
                assertThat(clock.instant()).isEqualTo(esperado);
            });
    }

    @Test
    @DisplayName("Sin perfil activo y con app.clock.fixed, el contexto falla al arrancar")
    void sinPerfilYConPropiedad_contextoNoArranca() {
        contextRunner
            .withPropertyValues("app.clock.fixed=2027-01-15T12:00:00")
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .hasRootCauseMessage("app.clock.fixed solo se permite con el perfil smoke o test (perfiles activos: [])");
            });
    }

    @ParameterizedTest
    @ValueSource(strings = {"prod", "production", "default", "prod,smoke"})
    @DisplayName("Con perfil no permitido (o prod combinado con smoke) y app.clock.fixed, el contexto falla al arrancar")
    void conPerfilNoPermitidoYPropiedad_contextoNoArranca(String perfiles) {
        contextRunner
            .withPropertyValues(
                "spring.profiles.active=" + perfiles,
                "app.clock.fixed=2027-01-15T12:00:00"
            )
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure())
                    .hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause()
                    .hasMessageContaining("app.clock.fixed solo se permite con el perfil smoke o test");
            });
    }

    @Test
    @DisplayName("Sin app.clock.fixed y sin perfil activo, devuelve Clock.system(America/Costa_Rica)")
    void sinPropiedadYSinPerfil_devuelveClockSystemCostaRica() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(Clock.class)).isEqualTo(Clock.system(HoraFiscal.ZONA));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"prod", "smoke", "test"})
    @DisplayName("Sin app.clock.fixed en cualquier perfil, devuelve Clock.system(America/Costa_Rica)")
    void sinPropiedadEnCualquierPerfil_devuelveClockSystemCostaRica(String perfil) {
        contextRunner
            .withPropertyValues("spring.profiles.active=" + perfil)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(Clock.class)).isEqualTo(Clock.system(HoraFiscal.ZONA));
            });
    }
}
