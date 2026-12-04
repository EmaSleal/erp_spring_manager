package db.migration;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-077 (ADR-092, ADR-093, criterios 1 y 2) — migración V73 sobre MySQL 8.0.32:
 * siembra secuencias_documento ('FAC', 0) con GREATEST(numero_actual - 1, máximo emitido de la serie activa, 0),
 * ignora números con otro formato (p. ej. FA01-00033), marca factura.numero_factura NOT NULL,
 * sustituye el índice único autogenerado por uk_factura_numero_factura sin ventana sin unicidad,
 * aborta con mensaje claro ante NULL o repetidos y es idempotente.
 */
@Testcontainers
@DisplayName("T-077 — migración V73: numeración interna de facturas y restricción única")
class V73NumeracionInternaFacturasIT {

    @Container
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedor("t077v73", "t077-it-mysql-v73");

    private Connection con;

    @BeforeEach
    void prepararEsquema() throws SQLException {
        con = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        try (Statement st = con.createStatement()) {
            for (String t : List.of("secuencias_documento", "factura", "configuracion_facturacion")) {
                st.execute("DROP TABLE IF EXISTS " + t);
            }
            st.execute("CREATE TABLE secuencias_documento ("
                + "tipo VARCHAR(30) NOT NULL, anio INT NOT NULL, ultimo INT NOT NULL, "
                + "PRIMARY KEY (tipo, anio)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            st.execute("CREATE TABLE configuracion_facturacion ("
                + "id INT NOT NULL AUTO_INCREMENT, serie_factura VARCHAR(10), prefijo_factura VARCHAR(10), "
                + "formato_numero VARCHAR(50), numero_inicial INT, numero_actual INT NOT NULL, activo BIT(1) NOT NULL, "
                + "PRIMARY KEY (id)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            // Estado como en producción: numero_factura nullable y con índice único autogenerado por Hibernate
            st.execute("CREATE TABLE factura ("
                + "id_factura INT NOT NULL AUTO_INCREMENT, numero_factura VARCHAR(50) DEFAULT NULL, "
                + "PRIMARY KEY (id_factura), UNIQUE KEY UKq4rschxwntd1d2yt1heie7l5j (numero_factura)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        }
    }

    @AfterEach
    void cerrar() throws SQLException {
        con.close();
    }

    @Test
    @DisplayName("escenario producción: numero_actual=41, FA-00033..FA-00040 y FA01-00033 → ultimo=40 (próxima FA-00041), NOT NULL y uk_factura_numero_factura")
    void escenarioProduccion() throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute("INSERT INTO configuracion_facturacion (serie_factura, prefijo_factura, formato_numero, numero_inicial, numero_actual, activo) "
                + "VALUES ('FA', NULL, '{serie}-{numero}', 1, 41, b'1')");
            st.execute("INSERT INTO factura (numero_factura) VALUES "
                + "('FA01-00033'), ('FA-00033'), ('FA-00034'), ('FA-00035'), ('FA-00036'), "
                + "('FA-00037'), ('FA-00038'), ('FA-00039'), ('FA-00040')");
        }

        V73__numeracion_interna_facturas.aplicar(con);

        assertThat(entero("SELECT ultimo FROM secuencias_documento WHERE tipo = 'FAC' AND anio = 0")).isEqualTo(40);
        // FA01-00033 no se renumera ni rompe el cálculo
        assertThat(entero("SELECT COUNT(*) FROM factura WHERE numero_factura = 'FA01-00033'")).isEqualTo(1);
        assertThat(texto("SELECT is_nullable FROM information_schema.columns "
            + "WHERE table_schema = DATABASE() AND table_name = 'factura' AND column_name = 'numero_factura'"))
            .isEqualTo("NO");
        assertThat(indicesUnicosFactura()).containsExactly("uk_factura_numero_factura");
    }

    @Test
    @DisplayName("si el máximo emitido de la serie supera numero_actual - 1, prevalece el máximo emitido")
    void maximoEmitidoSuperaNumeroActual() throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute("INSERT INTO configuracion_facturacion (serie_factura, prefijo_factura, formato_numero, numero_inicial, numero_actual, activo) "
                + "VALUES ('FA', NULL, '{serie}-{numero}', 1, 30, b'1')");
            st.execute("INSERT INTO factura (numero_factura) VALUES ('FA-00040'), ('FA-00045'), ('FA01-00999')");
        }

        V73__numeracion_interna_facturas.aplicar(con);

        // FA01-00999 tiene otra serie y se ignora; entre 30-1=29 y FA-00045 gana 45
        assertThat(entero("SELECT ultimo FROM secuencias_documento WHERE tipo = 'FAC' AND anio = 0")).isEqualTo(45);
    }

    @Test
    @DisplayName("si existe alguna factura con numero_factura NULL, aborta con mensaje claro sin tocar el esquema")
    void numeroFacturaNuloAborta() throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute("INSERT INTO configuracion_facturacion (serie_factura, prefijo_factura, formato_numero, numero_inicial, numero_actual, activo) "
                + "VALUES ('FA', NULL, '{serie}-{numero}', 1, 41, b'1')");
            st.execute("INSERT INTO factura (numero_factura) VALUES ('FA-00040'), (NULL)");
        }

        assertThatThrownBy(() -> V73__numeracion_interna_facturas.aplicar(con))
            .isInstanceOf(FlywayException.class)
            .hasMessageContaining("numero_factura NULL")
            .hasMessageContaining("id_factura");

        assertThat(texto("SELECT is_nullable FROM information_schema.columns "
            + "WHERE table_schema = DATABASE() AND table_name = 'factura' AND column_name = 'numero_factura'"))
            .isEqualTo("YES");
        assertThat(indicesUnicosFactura()).containsExactly("UKq4rschxwntd1d2yt1heie7l5j");
        assertThat(entero("SELECT COUNT(*) FROM secuencias_documento WHERE tipo = 'FAC' AND anio = 0")).isZero();
    }

    @Test
    @DisplayName("si existen números repetidos (sin índice único previo), aborta con mensaje claro sin tocar el esquema")
    void repetidosAbortan() throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute("ALTER TABLE factura DROP INDEX UKq4rschxwntd1d2yt1heie7l5j");
            st.execute("INSERT INTO configuracion_facturacion (serie_factura, prefijo_factura, formato_numero, numero_inicial, numero_actual, activo) "
                + "VALUES ('FA', NULL, '{serie}-{numero}', 1, 41, b'1')");
            st.execute("INSERT INTO factura (numero_factura) VALUES ('FA-00040'), ('FA-00040')");
        }

        assertThatThrownBy(() -> V73__numeracion_interna_facturas.aplicar(con))
            .isInstanceOf(FlywayException.class)
            .hasMessageContaining("FA-00040 (2 filas)");

        assertThat(indicesUnicosFactura()).isEmpty();
        assertThat(entero("SELECT COUNT(*) FROM secuencias_documento WHERE tipo = 'FAC' AND anio = 0")).isZero();
    }

    @Test
    @DisplayName("es idempotente y nunca retrocede una secuencia que ya avanzó")
    void idempotenteYNoRetrocede() throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute("INSERT INTO configuracion_facturacion (serie_factura, prefijo_factura, formato_numero, numero_inicial, numero_actual, activo) "
                + "VALUES ('FA', NULL, '{serie}-{numero}', 1, 41, b'1')");
            st.execute("INSERT INTO factura (numero_factura) VALUES ('FA-00040')");
        }

        V73__numeracion_interna_facturas.aplicar(con);
        try (Statement st = con.createStatement()) {
            st.execute("UPDATE secuencias_documento SET ultimo = 75 WHERE tipo = 'FAC' AND anio = 0");
        }

        V73__numeracion_interna_facturas.aplicar(con);

        assertThat(entero("SELECT ultimo FROM secuencias_documento WHERE tipo = 'FAC' AND anio = 0")).isEqualTo(75);
        assertThat(indicesUnicosFactura()).containsExactly("uk_factura_numero_factura");
    }

    private List<String> indicesUnicosFactura() throws SQLException {
        List<String> indices = new ArrayList<>();
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT DISTINCT index_name FROM information_schema.statistics "
                 + "WHERE table_schema = DATABASE() AND table_name = 'factura' AND non_unique = 0 "
                 + "AND index_name <> 'PRIMARY' ORDER BY index_name")) {
            while (rs.next()) {
                indices.add(rs.getString(1));
            }
        }
        return indices;
    }

    private String texto(String sql) throws SQLException {
        try (Statement st = con.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private int entero(String sql) throws SQLException {
        try (Statement st = con.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
