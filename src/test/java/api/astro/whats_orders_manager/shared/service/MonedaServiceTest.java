package api.astro.whats_orders_manager.shared.service;

import api.astro.whats_orders_manager.modules.facturacion.model.ConfiguracionFacturacion;
import api.astro.whats_orders_manager.modules.facturacion.service.ConfiguracionFacturacionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@DisplayName("MonedaService — símbolo funcional y símbolo de facturación")
class MonedaServiceTest {

    private final ConfiguracionFacturacionService configService = mock(ConfiguracionFacturacionService.class);
    private final MonedaService service = new MonedaService(configService);

    private ConfiguracionFacturacion config(String moneda, String simbolo) {
        ConfiguracionFacturacion c = new ConfiguracionFacturacion();
        c.setMoneda(moneda);
        c.setSimboloMoneda(simbolo);
        return c;
    }

    @Test
    @DisplayName("simboloFuncional() es siempre ₡ y no lee la configuración de facturación")
    void simboloFuncional_esConstanteSinLeerConfiguracion() {
        assertThat(service.simboloFuncional()).isEqualTo("₡");
        verifyNoInteractions(configService);
    }

    @Test
    @DisplayName("el símbolo personalizado de la configuración tiene prioridad sobre el derivado del código")
    void simboloPersonalizado_tienePrioridad() {
        when(configService.getConfiguracionActiva()).thenReturn(Optional.of(config("USD", "US$")));
        assertThat(service.obtenerSimboloMoneda()).isEqualTo("US$");
    }

    @Test
    @DisplayName("sin símbolo personalizado (vacío o en blanco) se deriva del código de moneda")
    void simboloVacio_seDerivaDelCodigo() {
        when(configService.getConfiguracionActiva()).thenReturn(Optional.of(config("USD", "")));
        assertThat(service.obtenerSimboloMoneda()).isEqualTo("$");
        when(configService.getConfiguracionActiva()).thenReturn(Optional.of(config("EUR", "  ")));
        assertThat(service.obtenerSimboloMoneda()).isEqualTo("€");
    }

    @Test
    @DisplayName("sin configuración activa el símbolo es ₡")
    void sinConfiguracion_colones() {
        when(configService.getConfiguracionActiva()).thenReturn(Optional.empty());
        assertThat(service.obtenerSimboloMoneda()).isEqualTo("₡");
    }

    @Test
    @DisplayName("el valor por defecto de ConfiguracionFacturacion.simboloMoneda es ₡")
    void configuracionFacturacion_simboloPorDefecto() {
        assertThat(new ConfiguracionFacturacion().getSimboloMoneda()).isEqualTo("₡");
    }
}
