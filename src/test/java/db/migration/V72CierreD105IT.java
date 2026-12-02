package db.migration;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-073 (ADR-087 §5-§6): V72 sobre MySQL 8.0.32, en tablas con el esquema de V65 (historial de períodos) y V71 (declaración):
 * el historial admite CIERRE_SIN_D105 y sigue rechazando otros valores, conserva las filas existentes; la declaración gana
 * motivo_borradores; el permiso crítico queda concedido a ADMIN y la migración es idempotente en datos.
 *
 * Base: MySQL en Testcontainers (t073-it-mysql-v72), tmpfs.
 */
@Testcontainers
@DisplayName("T-073 — migración V72 (cierre sin D-105, motivo de borradores, permiso)")
class V72CierreD105IT {

    @Container
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedor("t073v72", "t073-it-mysql-v72");

    private Connection con;

    @BeforeEach
    void sembrar() throws SQLException {
        if (con != null) {
            con.close();
        }
        con = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        try (Statement st = con.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS = 0");
            for (String t : List.of("periodos_contables_historial", "periodos_contables", "declaracion_rts", "rol_permiso", "permiso", "rol")) {
                st.execute("DROP TABLE IF EXISTS " + t);
            }
            st.execute("SET FOREIGN_KEY_CHECKS = 1");
            st.execute("CREATE TABLE periodos_contables (id BIGINT NOT NULL AUTO_INCREMENT, PRIMARY KEY (id))");
            st.execute("CREATE TABLE periodos_contables_historial (id BIGINT NOT NULL AUTO_INCREMENT, periodo_id BIGINT NOT NULL, "
                    + "accion VARCHAR(12) NOT NULL, usuario_id INT NULL, usuario_nombre VARCHAR(120) NOT NULL, "
                    + "fecha_hora DATETIME NOT NULL, motivo VARCHAR(300) NOT NULL, total_debe DECIMAL(15,2) NULL, "
                    + "total_haber DECIMAL(15,2) NULL, cantidad_asientos INT NULL, PRIMARY KEY (id), KEY idx_pch_periodo (periodo_id), "
                    + "CONSTRAINT fk_pch_periodo FOREIGN KEY (periodo_id) REFERENCES periodos_contables (id), "
                    + "CONSTRAINT ck_pch_accion CHECK (accion IN ('CIERRE', 'REAPERTURA')))");
            st.execute("CREATE TABLE declaracion_rts (id BIGINT NOT NULL AUTO_INCREMENT, PRIMARY KEY (id))");
            st.execute("CREATE TABLE rol (id_rol int NOT NULL AUTO_INCREMENT, codigo varchar(50) NOT NULL, PRIMARY KEY (id_rol))");
            st.execute("CREATE TABLE permiso (id_permiso int NOT NULL AUTO_INCREMENT, codigo varchar(100) NOT NULL, "
                    + "nombre varchar(200), descripcion varchar(500), categoria varchar(50), es_critico bit(1), activo bit(1), "
                    + "create_by int, create_date datetime, update_by int, update_date datetime, PRIMARY KEY (id_permiso), "
                    + "UNIQUE KEY uk_permiso_codigo (codigo))");
            st.execute("CREATE TABLE rol_permiso (id_rol int NOT NULL, id_permiso int NOT NULL, PRIMARY KEY (id_rol, id_permiso))");
            st.execute("INSERT INTO rol (codigo) VALUES ('ADMIN'), ('GERENTE')");
            st.execute("INSERT INTO periodos_contables (id) VALUES (1)");
            st.execute("INSERT INTO periodos_contables_historial (periodo_id, accion, usuario_nombre, fecha_hora, motivo) "
                    + "VALUES (1, 'CIERRE', 'Ana', NOW(), 'Cierre mensual'), (1, 'REAPERTURA', 'Ana', NOW(), 'Se corrige un asiento')");
            st.execute("INSERT INTO declaracion_rts (id) VALUES (1)");
        }
    }

    private String texto(String sql) throws SQLException {
        try (Statement st = con.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private void migrar() {
        DriverManagerDataSource ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V72__cierre_d105_bloqueo.sql")).execute(ds);
    }

    @Test
    @DisplayName("el historial admite CIERRE_SIN_D105, conserva sus filas y sigue rechazando otras acciones")
    void historial() throws Exception {
        assertThatThrownBy(() -> con.createStatement().execute("INSERT INTO periodos_contables_historial "
                + "(periodo_id, accion, usuario_nombre, fecha_hora, motivo) VALUES (1, 'CIERRE_SIN_D105', 'x', NOW(), 'm')"))
                .isInstanceOf(SQLException.class);
        migrar();

        assertThat(texto("SELECT COUNT(*) FROM periodos_contables_historial")).isEqualTo("2");
        assertThat(texto("SELECT accion FROM periodos_contables_historial ORDER BY id LIMIT 1")).isEqualTo("CIERRE");
        con.createStatement().execute("INSERT INTO periodos_contables_historial (periodo_id, accion, usuario_nombre, fecha_hora, motivo) "
                + "VALUES (1, 'CIERRE_SIN_D105', 'Ana', NOW(), 'Trimestre sin compras del RTS')");
        assertThat(texto("SELECT accion FROM periodos_contables_historial ORDER BY id DESC LIMIT 1")).isEqualTo("CIERRE_SIN_D105");
        assertThatThrownBy(() -> con.createStatement().execute("INSERT INTO periodos_contables_historial "
                + "(periodo_id, accion, usuario_nombre, fecha_hora, motivo) VALUES (1, 'OTRA', 'x', NOW(), 'm')"))
                .isInstanceOf(SQLException.class);
        assertThat(texto("SELECT character_maximum_length FROM information_schema.columns WHERE table_schema = 't073v72' "
                + "AND table_name = 'periodos_contables_historial' AND column_name = 'accion'")).isEqualTo("20");
    }

    @Test
    @DisplayName("la declaración gana motivo_borradores (nulo en las existentes, hasta 300 caracteres)")
    void motivoBorradores() throws Exception {
        migrar();
        assertThat(texto("SELECT motivo_borradores FROM declaracion_rts WHERE id = 1")).isNull();
        assertThat(texto("SELECT character_maximum_length FROM information_schema.columns WHERE table_schema = 't073v72' "
                + "AND table_name = 'declaracion_rts' AND column_name = 'motivo_borradores'")).isEqualTo("300");
        assertThat(texto("SELECT is_nullable FROM information_schema.columns WHERE table_schema = 't073v72' "
                + "AND table_name = 'declaracion_rts' AND column_name = 'motivo_borradores'")).isEqualTo("YES");
    }

    @Test
    @DisplayName("el permiso crítico de Contabilidad se concede solo a ADMIN")
    void permiso() throws Exception {
        migrar();
        assertThat(texto("SELECT CONCAT(categoria, '/', es_critico + 0, '/', activo + 0) FROM permiso "
                + "WHERE codigo = 'CONTABILIDAD_PERIODO_CERRAR_SIN_D105'")).isEqualTo("Contabilidad/1/1");
        assertThat(texto("SELECT GROUP_CONCAT(r.codigo) FROM rol_permiso rp JOIN rol r ON r.id_rol = rp.id_rol "
                + "JOIN permiso p ON p.id_permiso = rp.id_permiso WHERE p.codigo = 'CONTABILIDAD_PERIODO_CERRAR_SIN_D105'"))
                .isEqualTo("ADMIN");
    }
}
