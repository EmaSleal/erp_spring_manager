package db.migration;

import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * T-072 (ADR-087, docs/diseno/DECLARACION_D105.md, adenda 2026-12-01): cuentas propias del régimen simplificado, separadas
 * por impuesto en gasto y pasivo. No toca ninguna cuenta del régimen general (1.1.03, 2.1.02.001, 2.1.02.002…).
 *
 * <pre>
 * 2.1.02.003  IVA del régimen simplificado por pagar                          hoja   PASIVO  ACREEDORA  (padre 2.1.02)  RTS_IVA_POR_PAGAR
 * 2.1.02.004  Impuesto sobre la renta del régimen simplificado por pagar      hoja   PASIVO  ACREEDORA  (padre 2.1.02)  RTS_RENTA_POR_PAGAR
 * 5.1.03      Impuestos y tributos                                            grupo  EGRESO  DEUDORA    (padre 5.1)
 * 5.1.03.001  Cuota del régimen simplificado (IVA)                            hoja   EGRESO  DEUDORA                   RTS_GASTO_CUOTA_IVA
 * 5.4         Impuesto sobre la renta                                         grupo  EGRESO  DEUDORA    (padre 5)
 * 5.4.01      Impuesto sobre la renta                                         grupo  EGRESO  DEUDORA
 * 5.4.01.001  Impuesto sobre la renta (régimen simplificado)                  hoja   EGRESO  DEUDORA                   RTS_GASTO_RENTA
 * </pre>
 *
 * <p>Se corre antes (V70) que el esquema de la declaración (V71) a propósito: si el catálogo tiene un código ocupado, la
 * migración se aborta sin haber cambiado nada más. Verificación (mismo criterio que V54): por cada código se busca la cuenta
 * existente. Libre → se crea. Existe y coincide exactamente (nombre, tipo, naturaleza, si acepta movimientos y código del
 * padre) → ya aplicada, se conserva. Existe con cualquier otra cosa (otro nombre o tipo) → se aborta nombrando el código y la
 * cuenta ocupante, sin crear nada. También aborta si faltan los padres «2.1.02», «5.1» o «5». Es idempotente. Todo ocurre en
 * la transacción de Flyway.
 */
public class V70__cuentas_declaracion_rts extends BaseJavaMigration {

    private static final Logger log = LoggerFactory.getLogger(V70__cuentas_declaracion_rts.class);

    static final String DESCRIPCION = "Declaración D-105 del régimen simplificado (ADR-087)";

    /** Cuenta que crea la migración; padre = código de la cuenta padre (existente o creada antes en la lista). */
    record Cuenta(String codigo, String nombre, String tipo, String naturaleza, boolean hoja, String padre) {
        int nivel() {
            return codigo.split("\\.").length;
        }
    }

    /** Clave de parametros_contables y la cuenta a la que apunta. */
    record Clave(String clave, String descripcion, String codigoCuenta) {
    }

    static final List<Cuenta> CUENTAS = List.of(
            new Cuenta("2.1.02.003", "IVA del régimen simplificado por pagar", "PASIVO", "ACREEDORA", true, "2.1.02"),
            new Cuenta("2.1.02.004", "Impuesto sobre la renta del régimen simplificado por pagar", "PASIVO", "ACREEDORA", true,
                    "2.1.02"),
            new Cuenta("5.1.03", "Impuestos y tributos", "EGRESO", "DEUDORA", false, "5.1"),
            new Cuenta("5.1.03.001", "Cuota del régimen simplificado (IVA)", "EGRESO", "DEUDORA", true, "5.1.03"),
            new Cuenta("5.4", "Impuesto sobre la renta", "EGRESO", "DEUDORA", false, "5"),
            new Cuenta("5.4.01", "Impuesto sobre la renta", "EGRESO", "DEUDORA", false, "5.4"),
            new Cuenta("5.4.01.001", "Impuesto sobre la renta (régimen simplificado)", "EGRESO", "DEUDORA", true, "5.4.01"));

    static final List<Clave> CLAVES = List.of(
            new Clave("RTS_IVA_POR_PAGAR", "IVA del régimen simplificado por pagar (D-105)", "2.1.02.003"),
            new Clave("RTS_RENTA_POR_PAGAR", "Renta del régimen simplificado por pagar (D-105)", "2.1.02.004"),
            new Clave("RTS_GASTO_CUOTA_IVA", "Gasto: cuota de IVA del régimen simplificado (D-105)", "5.1.03.001"),
            new Clave("RTS_GASTO_RENTA", "Gasto: impuesto sobre la renta del régimen simplificado (D-105)", "5.4.01.001"));

    @Override
    public void migrate(Context context) throws Exception {
        aplicar(context.getConnection());
    }

    /** Fila existente de cuentas_contables. */
    private record Existente(long id, String nombre, String tipo, String naturaleza, boolean acepta, String padre) {}

    static void aplicar(Connection con) throws SQLException {
        // 1. Verificar todo antes de escribir: ninguna cuenta ocupada por otra y existen los padres
        List<String> conflictos = new ArrayList<>();
        List<Cuenta> porCrear = new ArrayList<>();
        for (Cuenta c : CUENTAS) {
            Existente e = buscar(con, c.codigo());
            if (e == null) {
                porCrear.add(c);
            } else if (!coincide(c, e)) {
                conflictos.add(String.format("%s ya existe como «%s» (%s, %s, %s, padre %s) y esta migración crea «%s» (%s, %s, %s, padre %s)",
                        c.codigo(), e.nombre(), e.tipo(), e.naturaleza(), e.acepta() ? "hoja" : "grupo", e.padre(),
                        c.nombre(), c.tipo(), c.naturaleza(), c.hoja() ? "hoja" : "grupo", c.padre()));
            }
        }
        if (!conflictos.isEmpty()) {
            throw new FlywayException("V70 abortada: los códigos de cuenta del régimen simplificado que debe crear están ocupados "
                    + "por otras cuentas. Libere o renombre esas cuentas (o elija otros códigos) y vuelva a migrar. Detalle: "
                    + String.join("; ", conflictos));
        }
        for (String padre : List.of("2.1.02", "5.1", "5")) {
            if (buscar(con, padre) == null) {
                throw new FlywayException("V70 abortada: falta la cuenta padre «" + padre + "» del plan de cuentas");
            }
        }

        // 2. Crear lo que falta (los padres van antes en la lista)
        for (Cuenta c : porCrear) {
            long padreId = buscar(con, c.padre()).id();
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO cuentas_contables (acepta_movimientos, activa, codigo, descripcion, naturaleza, "
                            + "nivel, nombre, tipo, cuenta_padre_id) VALUES (?, 1, ?, ?, ?, ?, ?, ?, ?)")) {
                ps.setBoolean(1, c.hoja());
                ps.setString(2, c.codigo());
                ps.setString(3, DESCRIPCION);
                ps.setString(4, c.naturaleza());
                ps.setInt(5, c.nivel());
                ps.setString(6, c.nombre());
                ps.setString(7, c.tipo());
                ps.setLong(8, padreId);
                ps.executeUpdate();
            }
            log.info("V70: cuenta {} «{}» creada", c.codigo(), c.nombre());
        }

        // 3. Claves de parametros_contables (INSERT … WHERE NOT EXISTS: una clave ya configurada no se pisa)
        for (Clave k : CLAVES) {
            long cuentaId = buscar(con, k.codigoCuenta()).id();
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO parametros_contables (clave, descripcion, cuenta_contable_id) "
                            + "SELECT ?, ?, ? FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM parametros_contables WHERE clave = ?)")) {
                ps.setString(1, k.clave());
                ps.setString(2, k.descripcion());
                ps.setLong(3, cuentaId);
                ps.setString(4, k.clave());
                ps.executeUpdate();
            }
        }
    }

    private static boolean coincide(Cuenta c, Existente e) {
        return c.nombre().equals(e.nombre()) && c.tipo().equals(e.tipo()) && c.naturaleza().equals(e.naturaleza())
                && c.hoja() == e.acepta() && c.padre().equals(e.padre());
    }

    private static Existente buscar(Connection con, String codigo) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT c.id, c.nombre, c.tipo, c.naturaleza, c.acepta_movimientos, p.codigo FROM cuentas_contables c "
                        + "LEFT JOIN cuentas_contables p ON p.id = c.cuenta_padre_id WHERE c.codigo = ?")) {
            ps.setString(1, codigo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Existente(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getBoolean(5), rs.getString(6)) : null;
            }
        }
    }
}
