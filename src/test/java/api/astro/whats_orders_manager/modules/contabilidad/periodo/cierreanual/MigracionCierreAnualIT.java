package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-069 criterio 1: verifica el SQL real de {@code V67__cierre_anual.sql} sobre MySQL 8.0.32
 * (cuentas 3.3 y 3.3.01, parámetros, tabla {@code cierres_anuales} con unicidad de VIGENTE por año,
 * FK {@code asientos_contables.cierre_anual_id} e idempotencia).
 */
@Testcontainers
@DisplayName("T-069 — migración V67: cuentas 3.3/3.3.01, parámetros, cierres_anuales y cierre_anual_id")
class MigracionCierreAnualIT {

    @Container
    @SuppressWarnings("resource")
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedor("t069m", "t069-it-mysql-migracion-cierre-anual");

    static DriverManagerDataSource ds;
    static JdbcTemplate jdbc;

    @BeforeAll
    static void migrar() {
        ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        jdbc = new JdbcTemplate(ds);

        jdbc.execute("CREATE TABLE cuentas_contables ("
            + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,"
            + "acepta_movimientos BIT(1) NOT NULL,"
            + "activa BIT(1) NOT NULL,"
            + "codigo VARCHAR(50) NOT NULL UNIQUE,"
            + "descripcion VARCHAR(500) NULL,"
            + "naturaleza VARCHAR(20) NOT NULL,"
            + "nivel INT NOT NULL,"
            + "nombre VARCHAR(200) NOT NULL,"
            + "tipo VARCHAR(20) NOT NULL,"
            + "cuenta_padre_id BIGINT NULL)");
        jdbc.execute("CREATE TABLE parametros_contables ("
            + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,"
            + "clave VARCHAR(100) NOT NULL UNIQUE,"
            + "descripcion VARCHAR(500) NULL,"
            + "cuenta_contable_id BIGINT NOT NULL)");
        jdbc.execute("CREATE TABLE asientos_contables ("
            + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,"
            + "numero VARCHAR(50) NOT NULL UNIQUE,"
            + "fecha DATE NOT NULL,"
            + "estado VARCHAR(20) NOT NULL)");

        jdbc.update("INSERT INTO cuentas_contables (id, acepta_movimientos, activa, codigo, naturaleza, nivel, nombre, tipo, cuenta_padre_id) "
            + "VALUES (36, 0, 1, '3', 'ACREEDORA', 1, 'Capital', 'CAPITAL', NULL),"
            + " (38, 0, 1, '3.2', 'ACREEDORA', 2, 'Utilidades Retenidas', 'CAPITAL', 36),"
            + " (47, 1, 1, '3.2.01', 'ACREEDORA', 3, 'Utilidades Retenidas', 'CAPITAL', 38)");

        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V67__cierre_anual.sql")).execute(ds);
    }

    @Test
    @DisplayName("crea cuentas 3.3 y 3.3.01, parámetros de cierre, FK cierre_anual_id y es idempotente")
    void cuentasParametrosYColumna_eIdempotencia() {
        Map<String, Object> c33 = jdbc.queryForMap(
            "SELECT nombre, tipo, naturaleza, acepta_movimientos+0 AS acepta, nivel, cuenta_padre_id FROM cuentas_contables WHERE codigo = '3.3'");
        assertThat(c33).containsEntry("nombre", "Resultados del ejercicio")
            .containsEntry("tipo", "CAPITAL").containsEntry("naturaleza", "ACREEDORA");
        assertThat(((Number) c33.get("acepta")).intValue()).isZero();
        assertThat(((Number) c33.get("nivel")).intValue()).isEqualTo(2);
        assertThat(((Number) c33.get("cuenta_padre_id")).longValue()).isEqualTo(36L);

        Map<String, Object> c3301 = jdbc.queryForMap(
            "SELECT nombre, tipo, naturaleza, acepta_movimientos+0 AS acepta, nivel FROM cuentas_contables WHERE codigo = '3.3.01'");
        assertThat(c3301).containsEntry("nombre", "Utilidad (pérdida) del ejercicio")
            .containsEntry("tipo", "CAPITAL").containsEntry("naturaleza", "ACREEDORA");
        assertThat(((Number) c3301.get("acepta")).intValue()).isEqualTo(1);
        assertThat(((Number) c3301.get("nivel")).intValue()).isEqualTo(3);

        assertThat(jdbc.queryForObject(
            "SELECT c.codigo FROM parametros_contables p JOIN cuentas_contables c ON c.id = p.cuenta_contable_id WHERE p.clave = 'CIERRE_RESULTADO_EJERCICIO'",
            String.class)).isEqualTo("3.3.01");
        assertThat(jdbc.queryForObject(
            "SELECT c.codigo FROM parametros_contables p JOIN cuentas_contables c ON c.id = p.cuenta_contable_id WHERE p.clave = 'CIERRE_UTILIDADES_RETENIDAS'",
            String.class)).isEqualTo("3.2.01");

        Integer colCount = jdbc.queryForObject(
            "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() "
                + "AND table_name = 'asientos_contables' AND column_name = 'cierre_anual_id'", Integer.class);
        assertThat(colCount).isEqualTo(1);

        // Segunda ejecución idempotente
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V67__cierre_anual.sql")).execute(ds);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cuentas_contables WHERE codigo = '3.3.01'", Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("cierres_anuales permite varios REVERTIDO por año pero a lo sumo un VIGENTE por año")
    void cierresAnuales_unicidadDeVigentePorAnio() {
        jdbc.update("INSERT INTO cierres_anuales (anio, estado, resultado_neto, cerrado_por_nombre, fecha_cierre) "
            + "VALUES (2026, 'REVERTIDO', 1000.00, 'sistema', NOW()), (2026, 'REVERTIDO', 1000.00, 'sistema', NOW()), "
            + "(2026, 'VIGENTE', 1000.00, 'sistema', NOW())");

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO cierres_anuales (anio, estado, resultado_neto, cerrado_por_nombre, fecha_cierre) "
                    + "VALUES (2026, 'VIGENTE', 2000.00, 'sistema', NOW())"))
            .isInstanceOf(DuplicateKeyException.class);
    }
}
