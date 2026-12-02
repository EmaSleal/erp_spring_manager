package api.astro.whats_orders_manager.modules.seguridad;

import api.astro.whats_orders_manager.modules.seguridad.config.MatrizPermisos;
import api.astro.whats_orders_manager.modules.seguridad.enums.Permiso;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** T-070: permisos del D-105; ver es de Reportes, gestionar los parámetros es crítico, de Configuración y solo de ADMIN. */
@DisplayName("T-070 — permisos del D-105")
class PermisosD105Test {

    @Test
    @DisplayName("REPORTE_D105_VER es de Reportes y no es crítico")
    void ver() {
        Permiso p = Permiso.valueOf("REPORTE_D105_VER");
        assertThat(p.getCategoria()).isEqualTo("Reportes");
        assertThat(p.esCritico()).isFalse();
        assertThat(p.getNombre()).isNotBlank();
    }

    @Test
    @DisplayName("REGIMEN_PARAMETROS_RTS_GESTIONAR es crítico, de Configuración y solo de ADMIN")
    void gestionar() {
        Permiso p = Permiso.valueOf("REGIMEN_PARAMETROS_RTS_GESTIONAR");
        assertThat(p.esCritico()).isTrue();
        assertThat(p.getCategoria()).isEqualTo("Configuración");
        assertThat(MatrizPermisos.getPermisos("ADMIN")).contains(p, Permiso.REPORTE_D105_VER);
        assertThat(MatrizPermisos.getPermisos("GERENTE")).doesNotContain(p);
        assertThat(MatrizPermisos.getPermisos("VENDEDOR")).doesNotContain(p);
    }

    @Test
    @DisplayName("T-072: D105_DECLARAR es de Contabilidad, no crítico, y solo ADMIN lo tiene")
    void declarar() {
        Permiso p = Permiso.valueOf("D105_DECLARAR");
        assertThat(p.getCategoria()).isEqualTo("Contabilidad");
        assertThat(p.esCritico()).isFalse();
        assertThat(p.getNombre()).isEqualTo("Declarar el D-105");
        assertThat(MatrizPermisos.getPermisos("ADMIN")).contains(p);
        assertThat(MatrizPermisos.getPermisos("GERENTE")).doesNotContain(p);
        assertThat(MatrizPermisos.getPermisos("VENDEDOR")).doesNotContain(p);
    }

    @Test
    @DisplayName("T-073: CONTABILIDAD_PERIODO_CERRAR_SIN_D105 es crítico, de Contabilidad, y solo ADMIN lo tiene")
    void cerrarSinD105() {
        Permiso p = Permiso.valueOf("CONTABILIDAD_PERIODO_CERRAR_SIN_D105");
        assertThat(p.getCategoria()).isEqualTo("Contabilidad");
        assertThat(p.esCritico()).isTrue();
        assertThat(MatrizPermisos.getPermisos("ADMIN")).contains(p);
        assertThat(MatrizPermisos.getPermisos("GERENTE")).doesNotContain(p);
        assertThat(MatrizPermisos.getPermisos("VENDEDOR")).doesNotContain(p);
    }
}
