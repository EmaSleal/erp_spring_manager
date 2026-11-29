package api.astro.whats_orders_manager.modules.regimen;

import api.astro.whats_orders_manager.modules.facturacion.repository.FacturaRepository;
import api.astro.whats_orders_manager.modules.regimen.enums.Regimen;
import api.astro.whats_orders_manager.modules.regimen.model.RegimenTributario;
import api.astro.whats_orders_manager.modules.regimen.panel.AvisoCierreService;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenTributarioService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** T-057 / T-061: el aviso de cierre enlaza al listado de facturas en /facturas/lista. */
@DisplayName("T-057 / T-061 — AvisoCierreService")
class AvisoCierreServiceTest {

    @Test
    @DisplayName("del 20-12 al 31-12 con tramo SIMPLIFICADO siguiente genera enlace a /facturas/lista?estadoFE=pendiente_cierre")
    void enlaceApuntaALista() {
        RegimenTributarioService regimenes = mock(RegimenTributarioService.class);
        FacturaRepository facturas = mock(FacturaRepository.class);
        RelojMutable reloj = new RelojMutable(LocalDate.of(2026, 12, 22));
        AvisoCierreService servicio = new AvisoCierreService(regimenes, facturas, reloj);

        LocalDate desde = LocalDate.of(2026, 9, 1);
        LocalDate hoy = LocalDate.of(2026, 12, 22);
        RegimenTributario tramo = new RegimenTributario();
        tramo.setRegimen(Regimen.GENERAL);
        tramo.setVigenteDesde(desde);

        when(regimenes.empiezaTramo(Regimen.SIMPLIFICADO, hoy, LocalDate.of(2027, 1, 1))).thenReturn(true);
        when(regimenes.vigenteEn(hoy)).thenReturn(tramo);
        when(facturas.contarPendientesCierre(desde, hoy)).thenReturn(3L);

        Optional<AvisoCierreService.AvisoCierre> aviso = servicio.obtener();

        assertThat(aviso).isPresent();
        assertThat(aviso.get().cantidad()).isEqualTo(3L);
        assertThat(aviso.get().enlace())
                .isEqualTo("/facturas/lista?estadoFE=pendiente_cierre&desdeCierre=2026-09-01&hastaCierre=2026-12-22");
    }

    @Test
    @DisplayName("antes del 20-12 no devuelve aviso")
    void fueraDeVentana() {
        RegimenTributarioService regimenes = mock(RegimenTributarioService.class);
        FacturaRepository facturas = mock(FacturaRepository.class);
        AvisoCierreService servicio = new AvisoCierreService(regimenes, facturas, new RelojMutable(LocalDate.of(2026, 12, 19)));

        assertThat(servicio.obtener()).isEmpty();
    }
}
