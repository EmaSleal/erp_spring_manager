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
 * T-066 (ADR-081, criterios 1 y 4) — migración V66 sobre MySQL 8.0.32 con las columnas de número de las cinco tablas:
 * siembra secuencias_documento con el máximo por tipo y año de cada formato vigente (el pago de cliente, por día),
 * ignora números con otro formato, es idempotente, crea el índice único de número donde falta y, si hay números
 * repetidos, se detiene y los lista sin crear índices ni cambiar datos.
 *
 * Base: MySQL en Testcontainers (t066-it-mysql-v66), tmpfs.
 */
@Testcontainers
@DisplayName("T-066 — migración V66: secuencias_documento y números únicos")
class V66SecuenciasDocumentoIT {

    @Container
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedor("t066v66", "t066-it-mysql-v66");

    private Connection con;

    @BeforeEach
    void tablas() throws SQLException {
        con = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        try (Statement st = con.createStatement()) {
            for (String t : List.of("secuencias_documento", "asientos_contables", "cuentas_por_pagar", "pagos_proveedor",
                    "ordenes_compra", "pagos")) {
                st.execute("DROP TABLE IF EXISTS " + t);
            }
            // asientos_contables con su índice único como en producción; las demás sin él, para que V66 lo cree
            st.execute("CREATE TABLE asientos_contables (id bigint NOT NULL AUTO_INCREMENT, numero varchar(50) DEFAULT NULL, "
                    + "fecha date NOT NULL, PRIMARY KEY (id), UNIQUE KEY idx_asiento_numero (numero))");
            st.execute("CREATE TABLE cuentas_por_pagar (id bigint NOT NULL AUTO_INCREMENT, numero varchar(20) NOT NULL, "
                    + "PRIMARY KEY (id), KEY idx_cpp_numero (numero))");
            st.execute("CREATE TABLE pagos_proveedor (id bigint NOT NULL AUTO_INCREMENT, numero varchar(20) NOT NULL, "
                    + "PRIMARY KEY (id))");
            st.execute("CREATE TABLE ordenes_compra (id bigint NOT NULL AUTO_INCREMENT, numero varchar(20) NOT NULL, "
                    + "PRIMARY KEY (id))");
            st.execute("CREATE TABLE pagos (id_pago bigint NOT NULL AUTO_INCREMENT, numero_pago varchar(20) NOT NULL, "
                    + "PRIMARY KEY (id_pago))");
            // ASI-2026-0010 con fecha 2025-12-31: numerado con el año del reloj (el caso de P-019)
            st.execute("INSERT INTO asientos_contables (numero, fecha) VALUES ('ASI-2025-0007', '2025-06-01'), "
                    + "('ASI-2025-0012', '2025-12-20'), ('ASI-2026-0009', '2026-01-05'), ('ASI-2026-0010', '2025-12-31'), "
                    + "('MANUAL-1', '2026-01-01'), (NULL, '2026-02-01')");
            st.execute("INSERT INTO cuentas_por_pagar (numero) VALUES ('CPP-2026-00003'), ('CPP-2026-00041'), "
                    + "('CPP-2025-00100')");
            st.execute("INSERT INTO pagos_proveedor (numero) VALUES ('PP-2026-00005')");
            st.execute("INSERT INTO ordenes_compra (numero) VALUES ('OC-2026-00002'), ('OC-2027-00001')");
            st.execute("INSERT INTO pagos (numero_pago) VALUES ('PAG-20260119-0001'), ('PAG-20260119-0003'), "
                    + "('PAG-20261231-0002')");
        }
    }

    @AfterEach
    void cerrar() throws SQLException {
        con.close();
    }

    @Test
    @DisplayName("siembra el máximo por tipo y año de cada formato e informa sin renumerar")
    void siembraPorTipoYAnio() throws SQLException {
        V66__secuencias_documento.aplicar(con);

        assertThat(secuencias()).containsExactly(
            "ASI/2025=12", "ASI/2026=10",
            "CPP/2025=100", "CPP/2026=41",
            "OC/2026=2", "OC/2027=1",
            "PAG-20260119/2026=3", "PAG-20261231/2026=2",
            "PP/2026=5");
        assertThat(texto("SELECT GROUP_CONCAT(numero ORDER BY id) FROM asientos_contables"))
            .isEqualTo("ASI-2025-0007,ASI-2025-0012,ASI-2026-0009,ASI-2026-0010,MANUAL-1");
    }

    @Test
    @DisplayName("es idempotente y nunca baja una secuencia que ya avanzó")
    void idempotente() throws SQLException {
        V66__secuencias_documento.aplicar(con);
        try (Statement st = con.createStatement()) {
            st.execute("UPDATE secuencias_documento SET ultimo = 50 WHERE tipo = 'ASI' AND anio = 2026");
        }

        V66__secuencias_documento.aplicar(con);

        assertThat(texto("SELECT ultimo FROM secuencias_documento WHERE tipo = 'ASI' AND anio = 2026")).isEqualTo("50");
        assertThat(secuencias()).hasSize(9);
    }

    @Test
    @DisplayName("criterio 4: crea el índice único de número donde falta y respeta el existente")
    void creaIndicesUnicosQueFaltan() throws SQLException {
        V66__secuencias_documento.aplicar(con);

        assertThat(indicesUnicos("asientos_contables")).containsExactly("idx_asiento_numero");
        assertThat(indicesUnicos("cuentas_por_pagar")).containsExactly("uk_cuentas_por_pagar_numero");
        assertThat(indicesUnicos("pagos_proveedor")).containsExactly("uk_pagos_proveedor_numero");
        assertThat(indicesUnicos("ordenes_compra")).containsExactly("uk_ordenes_compra_numero");
        assertThat(indicesUnicos("pagos")).containsExactly("uk_pagos_numero_pago");
    }

    @Test
    @DisplayName("criterio 4: con números repetidos se detiene, los lista y no cambia nada")
    void repetidosDetienenLaMigracion() throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute("INSERT INTO cuentas_por_pagar (numero) VALUES ('CPP-2026-00041')");
            st.execute("INSERT INTO pagos (numero_pago) VALUES ('PAG-20260119-0003')");
        }

        assertThatThrownBy(() -> V66__secuencias_documento.aplicar(con))
            .isInstanceOf(FlywayException.class)
            .hasMessageContaining("cuentas_por_pagar.numero CPP-2026-00041 (2 filas)")
            .hasMessageContaining("pagos.numero_pago PAG-20260119-0003 (2 filas)");

        assertThat(indicesUnicos("cuentas_por_pagar")).isEmpty();
        assertThat(indicesUnicos("pagos_proveedor")).isEmpty();
        assertThat(texto("SELECT COUNT(*) FROM cuentas_por_pagar")).isEqualTo("4");
        assertThat(texto("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
            + "AND table_name = 'secuencias_documento'")).isEqualTo("0");
    }

    private List<String> secuencias() throws SQLException {
        List<String> filas = new ArrayList<>();
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT tipo, anio, ultimo FROM secuencias_documento ORDER BY tipo, anio")) {
            while (rs.next()) {
                filas.add(rs.getString(1) + "/" + rs.getInt(2) + "=" + rs.getInt(3));
            }
        }
        return filas;
    }

    private List<String> indicesUnicos(String tabla) throws SQLException {
        List<String> indices = new ArrayList<>();
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT DISTINCT index_name FROM information_schema.statistics "
                 + "WHERE table_schema = DATABASE() AND table_name = '" + tabla + "' AND non_unique = 0 "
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
}
