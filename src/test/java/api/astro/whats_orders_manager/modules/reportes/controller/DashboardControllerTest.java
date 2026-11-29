package api.astro.whats_orders_manager.modules.reportes.controller;

import api.astro.whats_orders_manager.modules.cliente.service.ClienteService;
import api.astro.whats_orders_manager.modules.facturacion.service.FacturaService;
import api.astro.whats_orders_manager.modules.producto.service.ProductoService;
import api.astro.whats_orders_manager.modules.seguridad.dto.ModuloDTO;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import api.astro.whats_orders_manager.shared.service.MonedaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.ui.Model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("T-061 — tarjeta de Facturación en DashboardController")
class DashboardControllerTest {

    private ClienteService clienteService;
    private ProductoService productoService;
    private FacturaService facturaService;
    private UsuarioService usuarioService;
    private MonedaService monedaService;
    private DashboardController controller;

    @BeforeEach
    void setUp() {
        clienteService = mock(ClienteService.class);
        productoService = mock(ProductoService.class);
        facturaService = mock(FacturaService.class);
        usuarioService = mock(UsuarioService.class);
        monedaService = mock(MonedaService.class);

        when(clienteService.count()).thenReturn(10L);
        when(productoService.count()).thenReturn(20L);
        when(facturaService.countByFechaToday()).thenReturn(3L);
        when(facturaService.sumTotalPendiente()).thenReturn(BigDecimal.ZERO);
        when(monedaService.obtenerSimboloMoneda()).thenReturn("₡");

        controller = new DashboardController(
                clienteService, productoService, facturaService, usuarioService, monedaService);
    }

    private ModuloDTO obtenerTarjetaFacturacionParaRol(String rol) {
        String email = rol.toLowerCase() + "@example.com";
        Usuario usuario = new Usuario();
        usuario.setNombre("Usuario " + rol);
        usuario.setEmail(email);
        usuario.setRol(rol);
        when(usuarioService.findByEmail(email)).thenReturn(Optional.of(usuario));

        UserDetails principal = User.withUsername(email).password("x").roles(rol).build();
        Authentication auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        Model model = new ExtendedModelMap();

        String vista = controller.mostrarDashboard(model, auth);
        assertThat(vista).isEqualTo("modules/presentacion/dashboard/dashboard");

        @SuppressWarnings("unchecked")
        List<ModuloDTO> modulos = (List<ModuloDTO>) model.getAttribute("modulos");
        assertThat(modulos).isNotNull();
        return modulos.stream()
                .filter(m -> "/facturas".equals(m.getRuta()))
                .findFirst()
                .orElseThrow();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "USER", "VENDEDOR", "VISUALIZADOR"})
    @DisplayName("tarjeta Facturación visible para ADMIN, USER, VENDEDOR y VISUALIZADOR con datos actualizados")
    void tarjetaFacturacionVisibleConMetadatosActualizados(String rol) {
        ModuloDTO tarjeta = obtenerTarjetaFacturacionParaRol(rol);

        assertThat(tarjeta.getNombre()).isEqualTo("Facturación");
        assertThat(tarjeta.getDescripcion()).isEqualTo("Panel operativo, facturas, comprobantes y pagos");
        assertThat(tarjeta.getIcono()).isEqualTo("fas fa-file-invoice");
        assertThat(tarjeta.getColor()).isEqualTo("var(--module-facturas)");
        assertThat(tarjeta.getRuta()).isEqualTo("/facturas");
        assertThat(tarjeta.isActivo()).isTrue();
        assertThat(tarjeta.isVisible()).isTrue();
        assertThat(tarjeta.getDescripcion()).doesNotContain("₡", "$", "CRC", "USD", "gráfico", "chart");
    }

    @Test
    @DisplayName("tarjeta Facturación mantiene visibilidad oculta para roles sin acceso en el dashboard (p. ej. GERENTE)")
    void tarjetaFacturacionNoVisibleParaGerente() {
        ModuloDTO tarjeta = obtenerTarjetaFacturacionParaRol("GERENTE");

        assertThat(tarjeta.getNombre()).isEqualTo("Facturación");
        assertThat(tarjeta.getRuta()).isEqualTo("/facturas");
        assertThat(tarjeta.isActivo()).isTrue();
        assertThat(tarjeta.isVisible()).isFalse();
    }
}
