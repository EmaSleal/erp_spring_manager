package api.astro.whats_orders_manager.modules.seguridad;

import api.astro.whats_orders_manager.modules.seguridad.config.MatrizPermisos;
import api.astro.whats_orders_manager.modules.seguridad.enums.Permiso;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** T-071: permisos de la integración gastos_entradas y de los borradores de compra. */
@DisplayName("T-071 — permisos de la integración y de los borradores")
class PermisosIntegracionGastosTest {

    @Test
    @DisplayName("INTEGRACION_GASTOS_COMPRAS_CREAR es de Integraciones; los borradores son de Cuentas por Pagar; ninguno es de GERENTE ni VENDEDOR")
    void permisos() {
        assertThat(Permiso.INTEGRACION_GASTOS_COMPRAS_CREAR.getCategoria()).isEqualTo("Integraciones");
        assertThat(Permiso.CUENTA_PAGAR_BORRADORES_GESTIONAR.getCategoria()).isEqualTo("Cuentas por Pagar");
        assertThat(MatrizPermisos.getPermisos("GERENTE"))
            .doesNotContain(Permiso.INTEGRACION_GASTOS_COMPRAS_CREAR, Permiso.CUENTA_PAGAR_BORRADORES_GESTIONAR);
        assertThat(MatrizPermisos.getPermisos("VENDEDOR"))
            .doesNotContain(Permiso.INTEGRACION_GASTOS_COMPRAS_CREAR, Permiso.CUENTA_PAGAR_BORRADORES_GESTIONAR);
        assertThat(MatrizPermisos.getPermisos("ADMIN")).contains(Permiso.CUENTA_PAGAR_BORRADORES_GESTIONAR);
    }
}
