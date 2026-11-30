package api.astro.whats_orders_manager.modules.politicas;

import api.astro.whats_orders_manager.modules.regimen.enums.Regimen;
import api.astro.whats_orders_manager.modules.regimen.model.RegimenTributario;
import api.astro.whats_orders_manager.modules.regimen.repository.RegimenTributarioRepository;
import api.astro.whats_orders_manager.modules.regimen.service.ConsultaDocumentosPorFecha;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenTributarioService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("T-070 — PoliticaRegimenReporte.intervalosSimplificado: días SIMPLIFICADO y excluidos")
class PoliticaRegimenReporteIntervalosTest {

    private static final ZoneId CR = ZoneId.of("America/Costa_Rica");

    private static RegimenTributario tramo(Regimen regimen, String desde) {
        return RegimenTributario.builder().id((long) desde.hashCode()).regimen(regimen).vigenteDesde(LocalDate.parse(desde))
            .fechaRegistro(LocalDateTime.of(2026, 1, 1, 0, 0)).build();
    }

    private static PoliticaRegimenReporte politica(RegimenTributario... tramos) {
        RegimenTributarioRepository repo = mock(RegimenTributarioRepository.class);
        when(repo.findAllByOrderByVigenteDesdeAsc()).thenReturn(new ArrayList<>(List.of(tramos)));
        Clock clock = Clock.fixed(LocalDate.of(2026, 11, 25).atTime(9, 0).atZone(CR).toInstant(), CR);
        return new PoliticaRegimenReporte(new RegimenTributarioService(repo, mock(ConsultaDocumentosPorFecha.class),
            mock(UsuarioActividadService.class), clock));
    }

    @Test
    @DisplayName("un trimestre entero simplificado no excluye días")
    void todoSimplificado() {
        var r = politica(tramo(Regimen.SIMPLIFICADO, "2027-01-01"))
            .intervalosSimplificado(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31));
        assertThat(r.simplificado()).containsExactly(new PoliticaRegimenReporte.Tramo(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31), null));
        assertThat(r.excluidos()).isEmpty();
        assertThat(r.diasExcluidos()).isZero();
    }

    @Test
    @DisplayName("un trimestre que cruza un tramo GENERAL excluye esos días con motivo")
    void cruzaGeneral() {
        var r = politica(tramo(Regimen.SIMPLIFICADO, "2026-01-01"), tramo(Regimen.GENERAL, "2026-11-16"), tramo(Regimen.SIMPLIFICADO, "2027-01-01"))
            .intervalosSimplificado(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31));
        assertThat(r.simplificado()).extracting(PoliticaRegimenReporte.Tramo::hasta).containsExactly(LocalDate.of(2026, 11, 15));
        assertThat(r.excluidos()).containsExactly(
            new PoliticaRegimenReporte.Tramo(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 12, 31), PoliticaRegimenReporte.MOTIVO_GENERAL));
        assertThat(r.diasExcluidos()).isEqualTo(46);
    }

    @Test
    @DisplayName("los días anteriores al primer tramo quedan excluidos como sin régimen definido, sin error")
    void sinRegimenDefinido() {
        var r = politica(tramo(Regimen.SIMPLIFICADO, "2027-02-01"))
            .intervalosSimplificado(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31));
        assertThat(r.excluidos()).containsExactly(
            new PoliticaRegimenReporte.Tramo(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), PoliticaRegimenReporte.MOTIVO_SIN_REGIMEN));
        assertThat(r.simplificado()).hasSize(1);
        assertThat(politica().intervalosSimplificado(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 10)).diasExcluidos()).isEqualTo(10);
    }
}
