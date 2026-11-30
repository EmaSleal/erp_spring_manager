package api.astro.whats_orders_manager.modules.d105;

import api.astro.whats_orders_manager.modules.d105.service.D105Periodo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("T-070 — D105Periodo: rangos trimestral y mensual")
class D105PeriodoTest {

    private static final LocalDate HOY = LocalDate.of(2027, 5, 10);

    @Test
    @DisplayName("sin parámetros es el trimestre de hoy según el reloj")
    void porDefectoTrimestreActual() {
        D105Periodo p = D105Periodo.resolver(null, null, null, null, HOY);
        assertThat(p.mensual()).isFalse();
        assertThat(p.desde()).isEqualTo(LocalDate.of(2027, 4, 1));
        assertThat(p.hasta()).isEqualTo(LocalDate.of(2027, 6, 30));
        assertThat(p.etiqueta()).isEqualTo("2027-T2");
    }

    @Test
    @DisplayName("trimestres y meses con sus fines de mes (año bisiesto incluido)")
    void rangos() {
        assertThat(D105Periodo.resolver("trimestral", 2027, 1, null, HOY).hasta()).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(D105Periodo.resolver("trimestral", 2027, 4, null, HOY).desde()).isEqualTo(LocalDate.of(2027, 10, 1));
        D105Periodo feb = D105Periodo.resolver("mensual", 2028, null, 2, HOY);
        assertThat(feb.desde()).isEqualTo(LocalDate.of(2028, 2, 1));
        assertThat(feb.hasta()).isEqualTo(LocalDate.of(2028, 2, 29));
        assertThat(feb.query()).isEqualTo("modo=mensual&anio=2028&mes=2");
        assertThat(D105Periodo.resolver("mensual", null, null, null, HOY).mes()).isEqualTo(5);
    }

    @Test
    @DisplayName("modo, trimestre, mes o año fuera de rango se rechazan")
    void invalidos() {
        assertThatThrownBy(() -> D105Periodo.resolver("anual", 2027, 1, 1, HOY)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> D105Periodo.resolver("trimestral", 2027, 5, null, HOY)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> D105Periodo.resolver("mensual", 2027, null, 13, HOY)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> D105Periodo.resolver("mensual", 1900, null, 1, HOY)).isInstanceOf(IllegalArgumentException.class);
    }
}
