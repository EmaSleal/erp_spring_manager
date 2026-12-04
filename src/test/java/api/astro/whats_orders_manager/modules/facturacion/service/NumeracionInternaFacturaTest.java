package api.astro.whats_orders_manager.modules.facturacion.service;

import api.astro.whats_orders_manager.modules.facturacion.model.ConfiguracionFacturacion;
import api.astro.whats_orders_manager.modules.facturacion.repository.ConfiguracionFacturacionRepository;
import api.astro.whats_orders_manager.modules.facturacion.service.impl.ConfiguracionFacturacionServiceImpl;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import api.astro.whats_orders_manager.shared.secuencia.SecuenciaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T-077 (ADR-092, ADR-093, criterios 3 y 4): numeración interna de facturas sobre SecuenciaService,
 * preservación del formato y protección contra retrocesos desde la pantalla de configuración.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("T-077 — numeración interna de facturas sobre SecuenciaService")
class NumeracionInternaFacturaTest {

    @Mock
    private ConfiguracionFacturacionRepository repository;

    private SecuenciaService secuenciaService;
    private ConfiguracionFacturacionServiceImpl service;
    private ConfiguracionFacturacion guardada;

    @BeforeEach
    void setUp() {
        secuenciaService = SecuenciaService.enMemoria();
        secuenciaService.adelantarA(NumeracionDocumentos.TIPO_FACTURA_INTERNA, NumeracionDocumentos.ANIO_CONTINUO, 40);

        service = new ConfiguracionFacturacionServiceImpl();
        ReflectionTestUtils.setField(service, "configuracionRepository", repository);
        ReflectionTestUtils.setField(service, "secuenciaService", secuenciaService);

        guardada = config("FA", null, "{serie}-{numero}", 1, 41);
        lenient().when(repository.findConfiguracionActiva()).thenReturn(Optional.of(guardada));
        lenient().when(repository.findById(1)).thenReturn(Optional.of(guardada));
        lenient().when(repository.save(any(ConfiguracionFacturacion.class))).thenAnswer(inv -> {
            guardada = inv.getArgument(0);
            return guardada;
        });
    }

    @Test
    @DisplayName("criterio 3: conserva el formato {serie}-{numero} con 5 dígitos y también {prefijo} o consecutivos > 99999")
    void formatoConservado() {
        ConfiguracionFacturacion fa = config("FA", null, "{serie}-{numero}", 1, 1);
        assertThat(fa.formatearNumeroFactura(41)).isEqualTo("FA-00041");
        assertThat(fa.formatearNumeroFactura(100001)).isEqualTo("FA-100001");

        ConfiguracionFacturacion conPrefijo = config("01", "FAC", "{prefijo}-{serie}-{numero}", 1, 1);
        assertThat(conPrefijo.formatearNumeroFactura(7)).isEqualTo("FAC-01-00007");
    }

    @Test
    @DisplayName("criterio 3 y 4: generarSiguienteNumeroFactura avanza la secuencia y la pantalla muestra el próximo real")
    void generaConsecutivoYReflejaEnPantalla() {
        assertThat(service.obtenerPreviewNumeroFactura()).isEqualTo("FA-00041");
        assertThat(service.getOrCreateConfiguracion().getNumeroActual()).isEqualTo(41);

        assertThat(service.generarSiguienteNumeroFactura()).isEqualTo("FA-00041");
        assertThat(service.generarSiguienteNumeroFactura()).isEqualTo("FA-00042");

        // La lectura de configuración y preview reflejan el próximo real (43) sin consumir secuencia
        assertThat(service.getOrCreateConfiguracion().getNumeroActual()).isEqualTo(43);
        assertThat(service.getConfiguracionActiva()).get().extracting(ConfiguracionFacturacion::getNumeroActual).isEqualTo(43);
        assertThat(service.obtenerPreviewNumeroFactura()).isEqualTo("FA-00043");
        // No ensució la entidad en memoria (ni llama a save)
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("criterio 4: editar numeroActual por debajo o igual al último emitido lanza IllegalStateException (409)")
    void retrocederNumeroActualRechazado() {
        ConfiguracionFacturacion intento = config("FA", null, "{serie}-{numero}", 1, 40);

        assertThatThrownBy(() -> service.update(intento))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("40")
                .hasMessageContaining("41");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("criterio 4: cambiar numeroInicial a un valor <= último emitido lanza IllegalStateException (409)")
    void retrocederNumeroInicialRechazado() {
        ConfiguracionFacturacion intento = config("FA", null, "{serie}-{numero}", 20, 41);

        assertThatThrownBy(() -> service.update(intento))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("número inicial")
                .hasMessageContaining("40");
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("criterio 4: editar otros campos manteniendo numeroInicial sin cambios y numeroActual vigente funciona")
    void editarOtrosCamposConNumeroInicialHistoricoFunciona() {
        ConfiguracionFacturacion edicion = config("FA", null, "{serie}-{numero}", 1, 41);
        edicion.setPdfRtsTitulo("Factura de venta RTS");

        ConfiguracionFacturacion actualizada = service.update(edicion);

        assertThat(actualizada.getPdfRtsTitulo()).isEqualTo("Factura de venta RTS");
        assertThat(service.generarSiguienteNumeroFactura()).isEqualTo("FA-00041");
    }

    @Test
    @DisplayName("criterio 4: adelantar numeroActual hacia arriba adelanta la secuencia para la siguiente factura")
    void adelantarNumeroActualAvanzaSecuencia() {
        ConfiguracionFacturacion edicion = config("FA", null, "{serie}-{numero}", 1, 100);

        service.update(edicion);

        assertThat(service.obtenerPreviewNumeroFactura()).isEqualTo("FA-00100");
        assertThat(service.generarSiguienteNumeroFactura()).isEqualTo("FA-00100");
        assertThat(service.getOrCreateConfiguracion().getNumeroActual()).isEqualTo(101);
    }

    private static ConfiguracionFacturacion config(String serie, String prefijo, String formato,
                                                   int inicial, int actual) {
        ConfiguracionFacturacion c = new ConfiguracionFacturacion();
        c.setId(1);
        c.setSerieFactura(serie);
        c.setPrefijoFactura(prefijo);
        c.setFormatoNumero(formato);
        c.setNumeroInicial(inicial);
        c.setNumeroActual(actual);
        c.setMoneda("CRC");
        c.setSimboloMoneda("₡");
        c.setDecimales(2);
        c.setPdfRtsTitulo("Factura — Régimen de Tributación Simplificada");
        c.setActivo(true);
        return c;
    }
}
