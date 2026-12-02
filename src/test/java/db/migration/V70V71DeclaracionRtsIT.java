package db.migration;

import api.astro.whats_orders_manager.config.MysqlZonaCostaRica;
import org.flywaydb.core.api.FlywayException;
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
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-072 (ADR-087, criterios 6, 8 y 10): V70 (cuentas y claves del RTS) y V71 (esquema de la declaración) sobre MySQL 8.0.32, en
 * tablas con el esquema real de cuentas_contables y parametros_contables y filas como las del dump de producción.
 *
 * V70: crea el árbol con padre, nivel, tipo y naturaleza correctos y las cuatro claves; es idempotente; no toca otras cuentas;
 * y si alguno de los siete códigos está ocupado por otra cuenta (otro nombre o tipo) aborta nombrando el código, sin crear nada.
 * V71: columna redondeo nula en los tramos existentes, ENUM de asientos ampliado conservando los valores, tablas nuevas, el índice
 * único de la ORIGINAL no anulada por año y trimestre, y el permiso D105_DECLARAR para ADMIN.
 *
 * Base: MySQL en Testcontainers (t072-it-mysql-v70), tmpfs.
 */
@Testcontainers
@DisplayName("T-072 — migraciones V70 (cuentas del RTS) y V71 (declaración D-105)")
class V70V71DeclaracionRtsIT {

    @Container
    static final MySQLContainer<?> MYSQL = MysqlZonaCostaRica.contenedor("t072v70", "t072-it-mysql-v70");

    private Connection con;

    @BeforeEach
    void sembrar() throws SQLException {
        if (con != null) {
            con.close();
        }
        con = DriverManager.getConnection(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        try (Statement st = con.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS = 0");
            for (String t : List.of("declaracion_rts_linea", "declaracion_rts_categoria", "declaracion_rts", "parametro_rts_cuenta",
                    "parametro_rts_categoria", "parametro_rts", "parametros_contables", "asientos_contables", "cuentas_contables",
                    "rol_permiso", "permiso", "rol")) {
                st.execute("DROP TABLE IF EXISTS " + t);
            }
            st.execute("SET FOREIGN_KEY_CHECKS = 1");
            st.execute("CREATE TABLE cuentas_contables (id bigint NOT NULL AUTO_INCREMENT, acepta_movimientos bit(1) NOT NULL, "
                    + "activa bit(1) NOT NULL, codigo varchar(20) NOT NULL, creado_por int DEFAULT NULL, "
                    + "descripcion varchar(500) DEFAULT NULL, fecha_creacion datetime(6) DEFAULT NULL, "
                    + "fecha_modificacion datetime(6) DEFAULT NULL, modificado_por int DEFAULT NULL, "
                    + "naturaleza enum('ACREEDORA','DEUDORA') NOT NULL, nivel int NOT NULL, nombre varchar(200) NOT NULL, "
                    + "tipo enum('ACTIVO','CAPITAL','EGRESO','INGRESO','PASIVO') NOT NULL, cuenta_padre_id bigint DEFAULT NULL, "
                    + "PRIMARY KEY (id), UNIQUE KEY idx_cuenta_codigo (codigo), "
                    + "CONSTRAINT fk_padre FOREIGN KEY (cuenta_padre_id) REFERENCES cuentas_contables (id))");
            st.execute("CREATE TABLE parametros_contables (id bigint NOT NULL AUTO_INCREMENT, clave varchar(100) NOT NULL, "
                    + "descripcion varchar(300) DEFAULT NULL, cuenta_contable_id bigint NOT NULL, PRIMARY KEY (id), "
                    + "UNIQUE KEY idx_param_clave (clave), CONSTRAINT fk_param FOREIGN KEY (cuenta_contable_id) "
                    + "REFERENCES cuentas_contables (id))");
            st.execute("CREATE TABLE asientos_contables (id bigint NOT NULL AUTO_INCREMENT, numero varchar(30) NOT NULL, "
                    + "tipo enum('AJUSTE','APERTURA','AUTOMATICO_COMPRA','AUTOMATICO_GASTO','AUTOMATICO_NOMINA','AUTOMATICO_PAGO',"
                    + "'AUTOMATICO_VENTA','CIERRE','INGRESO','MANUAL','AUTOMATICO_NOTA_CREDITO',"
                    + "'AUTOMATICO_DEVOLUCION_SALDO_FAVOR') NOT NULL, PRIMARY KEY (id))");
            st.execute("INSERT INTO asientos_contables (id, numero, tipo) VALUES (1, 'AS-1', 'AUTOMATICO_PAGO')");
            st.execute("CREATE TABLE rol (id_rol int NOT NULL AUTO_INCREMENT, codigo varchar(50) NOT NULL, PRIMARY KEY (id_rol))");
            st.execute("CREATE TABLE permiso (id_permiso int NOT NULL AUTO_INCREMENT, codigo varchar(100) NOT NULL, "
                    + "nombre varchar(200), descripcion varchar(500), categoria varchar(50), es_critico bit(1), activo bit(1), "
                    + "create_by int, create_date datetime, update_by int, update_date datetime, PRIMARY KEY (id_permiso), "
                    + "UNIQUE KEY uk_permiso_codigo (codigo))");
            st.execute("CREATE TABLE rol_permiso (id_rol int NOT NULL, id_permiso int NOT NULL, PRIMARY KEY (id_rol, id_permiso))");
            st.execute("INSERT INTO rol (codigo) VALUES ('ADMIN'), ('GERENTE')");
            cuenta(st, 32, "1", "Activo", "ACTIVO", "DEUDORA", 1, "NULL", false);
            cuenta(st, 33, "1.1", "Activo Corriente", "ACTIVO", "DEUDORA", 2, "32", false);
            cuenta(st, 40, "2", "Pasivo", "PASIVO", "ACREEDORA", 1, "NULL", false);
            cuenta(st, 41, "2.1", "Pasivo Corriente", "PASIVO", "ACREEDORA", 2, "40", false);
            cuenta(st, 42, "2.1.02", "Impuestos por Pagar", "PASIVO", "ACREEDORA", 3, "41", false);
            cuenta(st, 43, "2.1.02.001", "IVA por pagar", "PASIVO", "ACREEDORA", 4, "42", true);
            cuenta(st, 26, "5", "Gastos", "EGRESO", "DEUDORA", 1, "NULL", false);
            cuenta(st, 27, "5.1", "Gastos de Operación", "EGRESO", "DEUDORA", 2, "26", false);
            cuenta(st, 5, "5.1.01", "Compras", "EGRESO", "DEUDORA", 3, "27", true);
            cuenta(st, 3, "1.1.03", "IVA Crédito Fiscal", "ACTIVO", "DEUDORA", 3, "33", true);
            st.execute("INSERT INTO parametros_contables (id, clave, descripcion, cuenta_contable_id) VALUES "
                    + "(1, 'CPP_CUENTA_COMPRAS', 'Débito compras a proveedores', 5)");
        }
    }

    private static void cuenta(Statement st, long id, String codigo, String nombre, String tipo, String naturaleza, int nivel,
                               String padre, boolean acepta) throws SQLException {
        st.execute("INSERT INTO cuentas_contables (id, acepta_movimientos, activa, codigo, naturaleza, nivel, nombre, tipo, "
                + "cuenta_padre_id) VALUES (" + id + ", " + (acepta ? "b'1'" : "b'0'") + ", b'1', '" + codigo + "', '"
                + naturaleza + "', " + nivel + ", '" + nombre + "', '" + tipo + "', " + padre + ")");
    }

    private String texto(String sql) throws SQLException {
        try (Statement st = con.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private long contar(String sql) throws SQLException {
        return Long.parseLong(texto(sql));
    }

    private List<String> arbol(String... codigos) throws SQLException {
        List<String> lineas = new ArrayList<>();
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT c.codigo, c.nombre, c.tipo, c.naturaleza, c.nivel, c.acepta_movimientos, "
                     + "p.codigo AS padre FROM cuentas_contables c LEFT JOIN cuentas_contables p ON p.id = c.cuenta_padre_id "
                     + "WHERE c.codigo IN ('" + String.join("','", codigos) + "') ORDER BY c.codigo")) {
            while (rs.next()) {
                lineas.add(rs.getString("codigo") + " " + rs.getString("nombre") + " [" + rs.getString("tipo") + " "
                        + rs.getString("naturaleza") + " n" + rs.getInt("nivel")
                        + (rs.getBoolean("acepta_movimientos") ? " hoja" : " grupo") + " padre=" + rs.getString("padre") + "]");
            }
        }
        return lineas;
    }

    private static final List<String> CODIGOS = List.of("2.1.02.003", "2.1.02.004", "5.1.03", "5.1.03.001", "5.4", "5.4.01",
            "5.4.01.001");

    // ── V70 ──────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("V70 crea el árbol con padre, nivel, tipo y naturaleza correctos, las cuatro claves, y no toca otras cuentas")
    void v70CreaElArbol() throws Exception {
        long antes = contar("SELECT COUNT(*) FROM cuentas_contables");
        String huellaAntes = texto("SELECT GROUP_CONCAT(CONCAT_WS('|', id, codigo, nombre, tipo, naturaleza, nivel, cuenta_padre_id, "
                + "acepta_movimientos) ORDER BY id) FROM cuentas_contables");

        V70__cuentas_declaracion_rts.aplicar(con);

        assertThat(contar("SELECT COUNT(*) FROM cuentas_contables")).isEqualTo(antes + 7);
        assertThat(texto("SELECT GROUP_CONCAT(CONCAT_WS('|', id, codigo, nombre, tipo, naturaleza, nivel, cuenta_padre_id, "
                + "acepta_movimientos) ORDER BY id) FROM cuentas_contables WHERE id <= 43")).isEqualTo(huellaAntes);
        assertThat(arbol(CODIGOS.toArray(String[]::new))).containsExactly(
                "2.1.02.003 IVA del régimen simplificado por pagar [PASIVO ACREEDORA n4 hoja padre=2.1.02]",
                "2.1.02.004 Impuesto sobre la renta del régimen simplificado por pagar [PASIVO ACREEDORA n4 hoja padre=2.1.02]",
                "5.1.03 Impuestos y tributos [EGRESO DEUDORA n3 grupo padre=5.1]",
                "5.1.03.001 Cuota del régimen simplificado (IVA) [EGRESO DEUDORA n4 hoja padre=5.1.03]",
                "5.4 Impuesto sobre la renta [EGRESO DEUDORA n2 grupo padre=5]",
                "5.4.01 Impuesto sobre la renta [EGRESO DEUDORA n3 grupo padre=5.4]",
                "5.4.01.001 Impuesto sobre la renta (régimen simplificado) [EGRESO DEUDORA n4 hoja padre=5.4.01]");
        assertThat(texto("SELECT GROUP_CONCAT(CONCAT(p.clave, '=', c.codigo) ORDER BY p.clave) FROM parametros_contables p "
                + "JOIN cuentas_contables c ON c.id = p.cuenta_contable_id WHERE p.clave LIKE 'RTS\\_%'"))
                .isEqualTo("RTS_GASTO_CUOTA_IVA=5.1.03.001,RTS_GASTO_RENTA=5.4.01.001,RTS_IVA_POR_PAGAR=2.1.02.003,"
                        + "RTS_RENTA_POR_PAGAR=2.1.02.004");
        assertThat(texto("SELECT c.codigo FROM parametros_contables p JOIN cuentas_contables c ON c.id = p.cuenta_contable_id "
                + "WHERE p.clave = 'CPP_CUENTA_COMPRAS'")).as("las claves del régimen general no cambian").isEqualTo("5.1.01");
    }

    @Test
    @DisplayName("V70 es idempotente: la segunda corrida no crea ni cambia nada")
    void v70Idempotente() throws Exception {
        V70__cuentas_declaracion_rts.aplicar(con);
        String huella = texto("SELECT GROUP_CONCAT(CONCAT_WS('|', id, codigo, nombre, cuenta_padre_id) ORDER BY id) FROM cuentas_contables");
        long claves = contar("SELECT COUNT(*) FROM parametros_contables");

        V70__cuentas_declaracion_rts.aplicar(con);

        assertThat(texto("SELECT GROUP_CONCAT(CONCAT_WS('|', id, codigo, nombre, cuenta_padre_id) ORDER BY id) FROM cuentas_contables"))
                .isEqualTo(huella);
        assertThat(contar("SELECT COUNT(*) FROM parametros_contables")).isEqualTo(claves);
    }

    @Test
    @DisplayName("V70 con 5.1.03.001 ocupada por «Servicios»: aborta nombrando el código y la cuenta, y no crea nada")
    void v70ConflictoServicios() throws Exception {
        cuenta(con.createStatement(), 60, "5.1.03", "Gastos varios", "EGRESO", "DEUDORA", 3, "27", false);
        cuenta(con.createStatement(), 61, "5.1.03.001", "Servicios", "EGRESO", "DEUDORA", 4, "60", true);
        long antes = contar("SELECT COUNT(*) FROM cuentas_contables");

        assertThatThrownBy(() -> V70__cuentas_declaracion_rts.aplicar(con)).isInstanceOf(FlywayException.class)
                .hasMessageContaining("V70 abortada").hasMessageContaining("5.1.03.001 ya existe como «Servicios»")
                .hasMessageContaining("5.1.03 ya existe como «Gastos varios»");

        assertThat(contar("SELECT COUNT(*) FROM cuentas_contables")).isEqualTo(antes);
        assertThat(contar("SELECT COUNT(*) FROM parametros_contables WHERE clave LIKE 'RTS\\_%'")).isZero();
    }

    @Test
    @DisplayName("V70: cada uno de los siete códigos ocupado por otra cuenta (otro nombre o tipo) aborta nombrando ese código")
    void v70ConflictoEnCadaCodigo() throws Exception {
        for (String codigo : CODIGOS) {
            sembrar();
            // misma jerarquía pero otro tipo y nombre: ocupa el código
            cuenta(con.createStatement(), 90, codigo, "Cuenta ajena", "ACTIVO", "DEUDORA", codigo.split("\\.").length, "32", true);
            long antes = contar("SELECT COUNT(*) FROM cuentas_contables");
            assertThatThrownBy(() -> V70__cuentas_declaracion_rts.aplicar(con)).as(codigo).isInstanceOf(FlywayException.class)
                    .hasMessageContaining(codigo + " ya existe como «Cuenta ajena»");
            assertThat(contar("SELECT COUNT(*) FROM cuentas_contables")).as(codigo).isEqualTo(antes);
        }
    }

    @Test
    @DisplayName("V70 con el mismo nombre pero otro tipo también falla (el código no puede cambiar de naturaleza)")
    void v70ConflictoSoloPorTipo() throws Exception {
        cuenta(con.createStatement(), 70, "2.1.02.003", "IVA del régimen simplificado por pagar", "ACTIVO", "DEUDORA", 4, "42", true);
        assertThatThrownBy(() -> V70__cuentas_declaracion_rts.aplicar(con)).isInstanceOf(FlywayException.class)
                .hasMessageContaining("2.1.02.003 ya existe");
    }

    @Test
    @DisplayName("V70 con un padre faltante (2.1.02) aborta con un mensaje claro")
    void v70SinPadre() throws Exception {
        try (Statement st = con.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS = 0");
            st.execute("DELETE FROM cuentas_contables WHERE codigo IN ('2.1.02', '2.1.02.001')");
            st.execute("SET FOREIGN_KEY_CHECKS = 1");
        }
        assertThatThrownBy(() -> V70__cuentas_declaracion_rts.aplicar(con)).isInstanceOf(FlywayException.class)
                .hasMessageContaining("falta la cuenta padre «2.1.02»");
    }

    // ── V71 ──────────────────────────────────────────────────────────────────

    private void v71() {
        DriverManagerDataSource ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V68__parametros_rts_d105.sql")).execute(ds);
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V71__declaracion_rts.sql")).execute(ds);
    }

    @Test
    @DisplayName("V71: redondeo nulo en los tramos existentes, ENUM ampliado conservando los valores, tablas y permiso para ADMIN")
    void v71Esquema() throws Exception {
        try (Statement st = con.createStatement()) {
            // V68 primero (sembrado como un tramo ya existente), luego V71
            DriverManagerDataSource ds = new DriverManagerDataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V68__parametros_rts_d105.sql")).execute(ds);
            st.execute("INSERT INTO parametro_rts (id, vigente_desde, factor_renta, base_con_iva, fecha_registro) "
                    + "VALUES (1, '2026-01-01', 0.010000, 1, NOW())");
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V71__declaracion_rts.sql")).execute(ds);
        }

        assertThat(texto("SELECT redondeo FROM parametro_rts WHERE id = 1")).isNull();
        assertThat(texto("SELECT is_nullable FROM information_schema.columns WHERE table_schema = 't072v70' "
                + "AND table_name = 'parametro_rts' AND column_name = 'redondeo'")).isEqualTo("YES");
        con.createStatement().execute("INSERT INTO parametro_rts (id, vigente_desde, factor_renta, base_con_iva, redondeo, "
                + "fecha_registro) VALUES (2, '2027-01-01', 0.010000, 1, 'COLONES', NOW())");
        assertThatThrownBy(() -> con.createStatement().execute("INSERT INTO parametro_rts (id, vigente_desde, factor_renta, "
                + "base_con_iva, redondeo, fecha_registro) VALUES (3, '2028-01-01', 0.010000, 1, 'REDONDEAR', NOW())"))
                .isInstanceOf(SQLException.class);

        String enumTipo = texto("SELECT column_type FROM information_schema.columns WHERE table_schema = 't072v70' "
                + "AND table_name = 'asientos_contables' AND column_name = 'tipo'");
        assertThat(enumTipo).isEqualTo("enum('AJUSTE','APERTURA','AUTOMATICO_COMPRA','AUTOMATICO_GASTO','AUTOMATICO_NOMINA',"
                + "'AUTOMATICO_PAGO','AUTOMATICO_VENTA','CIERRE','INGRESO','MANUAL','AUTOMATICO_NOTA_CREDITO',"
                + "'AUTOMATICO_DEVOLUCION_SALDO_FAVOR','AUTOMATICO_IMPUESTO')");
        assertThat(texto("SELECT tipo FROM asientos_contables WHERE id = 1")).as("las filas existentes no cambian").isEqualTo("AUTOMATICO_PAGO");
        con.createStatement().execute("INSERT INTO asientos_contables (id, numero, tipo) VALUES (2, 'AS-2', 'AUTOMATICO_IMPUESTO')");

        assertThat(contar("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 't072v70' AND table_name IN "
                + "('declaracion_rts', 'declaracion_rts_categoria', 'declaracion_rts_linea')")).isEqualTo(3);
        assertThat(texto("SELECT GROUP_CONCAT(p.codigo) FROM permiso p JOIN rol_permiso rp ON rp.id_permiso = p.id_permiso "
                + "JOIN rol r ON r.id_rol = rp.id_rol WHERE r.codigo = 'ADMIN' AND p.codigo = 'D105_DECLARAR'"))
                .isEqualTo("D105_DECLARAR");
        assertThat(contar("SELECT COUNT(*) FROM rol_permiso rp JOIN permiso p ON p.id_permiso = rp.id_permiso "
                + "JOIN rol r ON r.id_rol = rp.id_rol WHERE r.codigo = 'GERENTE' AND p.codigo = 'D105_DECLARAR'")).isZero();
    }

    private void declaracion(String tipo, String estado, int anio, int trimestre) throws SQLException {
        con.createStatement().execute("INSERT INTO declaracion_rts (anio, trimestre, tipo, estado, parametro_rts_id, redondeo, "
                + "total_computable, cuota_iva, renta, cuota_total, fecha_calculo) SELECT " + anio + ", " + trimestre + ", '" + tipo
                + "', '" + estado + "', id, 'COLONES', 1000, 20, 10, 30, NOW() FROM parametro_rts WHERE id = 2");
    }

    @Test
    @DisplayName("V71: una sola ORIGINAL no anulada por año y trimestre; rectificativas, anuladas y otros trimestres no chocan")
    void v71UnicaOriginalActiva() throws Exception {
        v71();
        con.createStatement().execute("INSERT INTO parametro_rts (id, vigente_desde, factor_renta, base_con_iva, redondeo, "
                + "fecha_registro) VALUES (2, '2027-01-01', 0.010000, 1, 'COLONES', NOW())");

        declaracion("ORIGINAL", "CALCULADA", 2027, 1);
        assertThatThrownBy(() -> declaracion("ORIGINAL", "PRESENTADA", 2027, 1)).isInstanceOf(SQLException.class)
                .hasMessageContaining("uk_declaracion_rts_original_activa");
        declaracion("ORIGINAL", "CALCULADA", 2027, 2);
        declaracion("ORIGINAL", "CALCULADA", 2028, 1);

        // rectificativas: varias, no chocan
        declaracion("RECTIFICATIVA", "PRESENTADA", 2027, 1);
        declaracion("RECTIFICATIVA", "CALCULADA", 2027, 1);

        // al anular la original, otra nueva es posible, y las anuladas se acumulan
        con.createStatement().execute("UPDATE declaracion_rts SET estado = 'ANULADA' WHERE anio = 2027 AND trimestre = 1 AND tipo = 'ORIGINAL'");
        declaracion("ORIGINAL", "CALCULADA", 2027, 1);
        con.createStatement().execute("UPDATE declaracion_rts SET estado = 'ANULADA' WHERE anio = 2027 AND trimestre = 1 AND tipo = 'ORIGINAL' AND estado = 'CALCULADA'");
        declaracion("ORIGINAL", "CALCULADA", 2027, 1);
        assertThat(contar("SELECT COUNT(*) FROM declaracion_rts WHERE anio = 2027 AND trimestre = 1 AND tipo = 'ORIGINAL'")).isEqualTo(3);

        // restricciones de dominio
        assertThatThrownBy(() -> declaracion("ORIGINAL", "OTRO", 2029, 1)).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> declaracion("ORIGINAL", "CALCULADA", 2029, 5)).isInstanceOf(SQLException.class);
    }

    @Test
    @DisplayName("V71: borrar una declaración borra sus categorías y líneas; la FK exige tramo existente")
    void v71CascadaYClaves() throws Exception {
        v71();
        con.createStatement().execute("INSERT INTO parametro_rts (id, vigente_desde, factor_renta, base_con_iva, redondeo, "
                + "fecha_registro) VALUES (2, '2027-01-01', 0.010000, 1, 'CENTIMOS', NOW())");
        declaracion("ORIGINAL", "CALCULADA", 2027, 1);
        String id = texto("SELECT id FROM declaracion_rts");
        con.createStatement().execute("INSERT INTO declaracion_rts_categoria (declaracion_rts_id, categoria, lineas, base_crc, iva_crc, "
                + "monto_computable, factor, cuota) VALUES (" + id + ", 'CAT_13', 1, 1000, 130, 1130, 0.020000, 22.60000000)");
        con.createStatement().execute("INSERT INTO declaracion_rts_linea (declaracion_rts_id, cxp_id, cxp_linea_id, categoria, "
                + "monto_computable, incluida, motivo) VALUES (" + id + ", 5, 9, 'CAT_13', 1130, 1, NULL)");
        assertThat(texto("SELECT cuota FROM declaracion_rts_categoria")).isEqualTo("22.60000000");
        assertThatThrownBy(() -> con.createStatement().execute("INSERT INTO declaracion_rts (anio, trimestre, tipo, estado, "
                + "parametro_rts_id, redondeo, total_computable, cuota_iva, renta, cuota_total, fecha_calculo) VALUES "
                + "(2030, 1, 'ORIGINAL', 'CALCULADA', 999, 'COLONES', 1, 1, 1, 2, NOW())")).isInstanceOf(SQLException.class);

        con.createStatement().execute("DELETE FROM declaracion_rts");
        assertThat(contar("SELECT COUNT(*) FROM declaracion_rts_categoria")).isZero();
        assertThat(contar("SELECT COUNT(*) FROM declaracion_rts_linea")).isZero();
    }
}
