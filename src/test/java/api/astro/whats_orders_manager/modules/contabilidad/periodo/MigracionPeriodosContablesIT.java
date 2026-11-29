package api.astro.whats_orders_manager.modules.contabilidad.periodo;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-064 (ADR-079 §7, revisión 1 criterio 5): verifica el SQL real de {@code V65__periodos_contables.sql}
 * sobre MySQL 8.0.32 en dos escenarios:
 * 1) Base histórica sin asientos previos a setiembre de 2026 -> cierra 2026-09 y 2026-10 con foto e historial.
 * 2) Base histórica con un asiento CONTABILIZADO en agosto de 2026 -> por cierre secuencial, V65 termina
 *    limpiamente pero no cierra ningún mes (ni agosto, ni setiembre, ni octubre), escenario cubierto por
 *    {@code docs/despliegue/PERIODOS_CONTABLES_V65.md}.
 */
@Testcontainers
@DisplayName("T-064 — migración V65: carga inicial de períodos contables y escenario con asiento en agosto 2026")
class MigracionPeriodosContablesIT {

    @Container
    @SuppressWarnings("resource")
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedor("t064m", "t064-it-mysql-migracion-periodos");

    @Test
    @DisplayName("sin asientos previos a setiembre 2026: cierra 2026-09 y 2026-10 con foto, historial y permisos ADMIN")
    void cargaInicial_sinAsientosAntesDeSetiembre_cierraSetiembreYOctubreConFotoEHistorial() {
        JdbcTemplate jdbc = prepararEsquema("v65_normal");
        insertarAsientoCuadrado(jdbc, 1, "ASI-2026-0001", "2026-09-15", "10000.00");
        insertarAsientoCuadrado(jdbc, 2, "ASI-2026-0002", "2026-10-20", "25000.00");

        ejecutarV65("v65_normal");

        List<Map<String, Object>> periodos = jdbc.queryForList(
            "SELECT anio, mes, estado, total_debe_cierre, total_haber_cierre, cantidad_asientos_cierre "
                + "FROM periodos_contables ORDER BY anio, mes");
        assertThat(periodos).hasSize(2);
        assertThat(periodos.get(0)).containsEntry("anio", 2026).containsEntry("mes", 9).containsEntry("estado", "CERRADO");
        assertThat(periodos.get(1)).containsEntry("anio", 2026).containsEntry("mes", 10).containsEntry("estado", "CERRADO");

        Integer totalesFoto = jdbc.queryForObject(
            "SELECT COUNT(*) FROM periodos_contables_foto WHERE es_total_general = TRUE", Integer.class);
        assertThat(totalesFoto).isEqualTo(2);

        List<Map<String, Object>> historial = jdbc.queryForList(
            "SELECT accion, usuario_nombre, motivo FROM periodos_contables_historial ORDER BY id");
        assertThat(historial).hasSize(2);
        assertThat(historial).allSatisfy(h -> {
            assertThat(h.get("accion")).isEqualTo("CIERRE");
            assertThat(h.get("usuario_nombre")).isEqualTo("sistema");
            assertThat(h.get("motivo")).isEqualTo("Carga inicial ADR-079");
        });

        Integer permisosAdmin = jdbc.queryForObject(
            "SELECT COUNT(*) FROM rol_permiso rp JOIN permiso p ON p.id_permiso = rp.id_permiso "
                + "WHERE p.codigo IN ('CONTABILIDAD_PERIODO_CERRAR', 'CONTABILIDAD_PERIODO_REABRIR')",
            Integer.class);
        assertThat(permisosAdmin).isEqualTo(2);
    }

    @Test
    @DisplayName("con un asiento CONTABILIZADO en agosto 2026: V65 aplica tablas y permisos, pero no cierra ningún mes (ni agosto, ni setiembre, ni octubre)")
    void cargaInicial_conAsientoContabilizadoEnAgosto2026_noCierraNingunMesPorCierreSecuencial() {
        JdbcTemplate jdbc = prepararEsquema("v65_agosto");
        // Asiento contabilizado y cuadrado en agosto de 2026 (anterior a 2026-09-01)
        insertarAsientoCuadrado(jdbc, 1, "ASI-2026-0001", "2026-08-15", "5000.00");
        insertarAsientoCuadrado(jdbc, 2, "ASI-2026-0002", "2026-09-15", "10000.00");
        insertarAsientoCuadrado(jdbc, 3, "ASI-2026-0003", "2026-10-20", "25000.00");

        ejecutarV65("v65_agosto");

        // Esquema, columnas de corrimiento y permisos existen correctamente
        Integer cols = jdbc.queryForObject(
            "SELECT COUNT(*) FROM information_schema.columns "
                + "WHERE table_schema = DATABASE() AND table_name = 'asientos_contables' "
                + "AND column_name IN ('fecha_original', 'motivo_corrimiento')",
            Integer.class);
        assertThat(cols).isEqualTo(2);

        Integer permisos = jdbc.queryForObject(
            "SELECT COUNT(*) FROM permiso WHERE codigo IN ('CONTABILIDAD_PERIODO_CERRAR', 'CONTABILIDAD_PERIODO_REABRIR')",
            Integer.class);
        assertThat(permisos).isEqualTo(2);

        // Comportamiento documentado de la carga inicial:
        // Setiembre exige NOT EXISTS(asientos < 2026-09-01) -> no cierra;
        // Octubre depende de que setiembre esté cerrado -> tampoco cierra.
        // Resultado: 0 meses cerrados (ninguno). El despliegue detecta esto con las consultas de
        // docs/despliegue/PERIODOS_CONTABLES_V65.md y cierra secuencialmente desde /contabilidad/periodos.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM periodos_contables", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM periodos_contables_foto", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM periodos_contables_historial", Integer.class)).isZero();
    }

    private JdbcTemplate prepararEsquema(String schema) {
        DriverManagerDataSource rootDs = new DriverManagerDataSource(
            MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        new JdbcTemplate(rootDs).execute("CREATE DATABASE IF NOT EXISTS `" + schema + "`");

        DriverManagerDataSource ds = dataSourcePara(schema);
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE factura (id_factura INT NOT NULL AUTO_INCREMENT PRIMARY KEY, create_date DATETIME NOT NULL)");
        jdbc.execute("CREATE TABLE cuentas_contables (id BIGINT NOT NULL PRIMARY KEY, codigo VARCHAR(50) NOT NULL, nombre VARCHAR(200) NOT NULL)");
        jdbc.execute("CREATE TABLE asientos_contables (id BIGINT NOT NULL PRIMARY KEY, numero VARCHAR(30) NOT NULL, fecha DATE NOT NULL, estado VARCHAR(20) NOT NULL)");
        jdbc.execute("CREATE TABLE detalles_asiento (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, asiento_id BIGINT NOT NULL, cuenta_id BIGINT NOT NULL, debe DECIMAL(15,2) NOT NULL, haber DECIMAL(15,2) NOT NULL)");
        jdbc.execute("CREATE TABLE nota_factura (id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, estado VARCHAR(20) NOT NULL, fecha_contable DATE NULL)");
        jdbc.execute("CREATE TABLE permiso (id_permiso BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, codigo VARCHAR(100) NOT NULL UNIQUE, nombre VARCHAR(150) NOT NULL, descripcion VARCHAR(255) NULL, categoria VARCHAR(100) NULL, es_critico BIT(1) NOT NULL, activo BIT(1) NOT NULL, create_by INT NULL, create_date DATETIME NULL, update_by INT NULL, update_date DATETIME NULL)");
        jdbc.execute("CREATE TABLE rol (id_rol BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, codigo VARCHAR(50) NOT NULL UNIQUE)");
        jdbc.execute("CREATE TABLE rol_permiso (id_rol BIGINT NOT NULL, id_permiso BIGINT NOT NULL, PRIMARY KEY (id_rol, id_permiso))");

        jdbc.update("INSERT INTO rol (id_rol, codigo) VALUES (1, 'ADMIN')");
        jdbc.update("INSERT INTO factura (create_date) VALUES ('2026-07-04 10:00:00')");
        jdbc.update("INSERT INTO cuentas_contables (id, codigo, nombre) VALUES (1, '1.1.01.001', 'Caja General'), (2, '4.1.01.001', 'Ingresos por Ventas')");
        return jdbc;
    }

    private void insertarAsientoCuadrado(JdbcTemplate jdbc, long id, String numero, String fecha, String monto) {
        jdbc.update("INSERT INTO asientos_contables (id, numero, fecha, estado) VALUES (?, ?, ?, 'CONTABILIZADO')", id, numero, fecha);
        jdbc.update("INSERT INTO detalles_asiento (asiento_id, cuenta_id, debe, haber) VALUES (?, 1, ?, 0.00), (?, 2, 0.00, ?)",
            id, monto, id, monto);
    }

    private void ejecutarV65(String schema) {
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V65__periodos_contables.sql"))
            .execute(dataSourcePara(schema));
    }

    private DriverManagerDataSource dataSourcePara(String schema) {
        String baseUrl = MYSQL.getJdbcUrl().replace("/" + MYSQL.getDatabaseName(), "/" + schema);
        return new DriverManagerDataSource(baseUrl, MYSQL.getUsername(), MYSQL.getPassword());
    }
}
