package db.migration;

import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * T-066 (ADR-081): numeración segura de documentos.
 *
 * <ol>
 *   <li>Crea {@code secuencias_documento (tipo, anio, ultimo)} con clave primaria (tipo, anio).</li>
 *   <li>Verifica que {@code numero} sea único en asientos, cuentas por pagar, pagos a proveedor y órdenes de compra, y
 *       {@code numero_pago} en pagos. Donde falte el índice único lo crea; si hay números repetidos que lo impiden, se
 *       detiene y los lista sin cambiar ningún dato (ADR-081 §4).</li>
 *   <li>Siembra la secuencia con el máximo actual de cada tipo y año, interpretando el formato vigente de cada número:
 *       {@code ASI-AAAA-####}, {@code CPP-AAAA-#####}, {@code PP-AAAA-#####}, {@code OC-AAAA-#####} y
 *       {@code PAG-AAAAMMDD-####} (este, por día: tipo {@code PAG-AAAAMMDD}). El año es el del número, no el de la
 *       fecha del documento: así la secuencia continúa donde la dejó el generador anterior.</li>
 * </ol>
 * No renumera nada (ADR-081 §5): solo informa en el log cuántos asientos tienen un año de número distinto al de su fecha.
 * Idempotente: una segunda ejecución no cambia nada.
 */
public class V66__secuencias_documento extends BaseJavaMigration {

    private static final Logger log = LoggerFactory.getLogger(V66__secuencias_documento.class);

    static final String TABLA = "secuencias_documento";

    /** Tabla → columna del número que debe ser única. */
    static final Map<String, String> NUMEROS = Map.of(
        "asientos_contables", "numero",
        "cuentas_por_pagar", "numero",
        "pagos_proveedor", "numero",
        "ordenes_compra", "numero",
        "pagos", "numero_pago");

    /** Orden fijo para crear los índices y para los mensajes. */
    private static final List<String> ORDEN = List.of(
        "asientos_contables", "cuentas_por_pagar", "pagos_proveedor", "ordenes_compra", "pagos");

    @Override
    public void migrate(Context context) throws Exception {
        aplicar(context.getConnection());
    }

    static void aplicar(Connection con) throws SQLException {
        DatabaseMetaData meta = con.getMetaData();
        String catalogo = con.getCatalog();

        // Primero los números únicos: si hay repetidos se detiene sin haber creado nada
        asegurarNumerosUnicos(con, meta, catalogo);

        try (Statement st = con.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS " + TABLA + " ("
                + "tipo VARCHAR(30) NOT NULL, "
                + "anio INT NOT NULL, "
                + "ultimo INT NOT NULL, "
                + "PRIMARY KEY (tipo, anio)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        }

        if (existeTabla(meta, catalogo, "asientos_contables")) {
            sembrar(con, "'ASI'", "asientos_contables", "numero", "^ASI-[0-9]{4}-[0-9]+$", 5, 10);
        }
        if (existeTabla(meta, catalogo, "cuentas_por_pagar")) {
            sembrar(con, "'CPP'", "cuentas_por_pagar", "numero", "^CPP-[0-9]{4}-[0-9]+$", 5, 10);
        }
        if (existeTabla(meta, catalogo, "pagos_proveedor")) {
            sembrar(con, "'PP'", "pagos_proveedor", "numero", "^PP-[0-9]{4}-[0-9]+$", 4, 9);
        }
        if (existeTabla(meta, catalogo, "ordenes_compra")) {
            sembrar(con, "'OC'", "ordenes_compra", "numero", "^OC-[0-9]{4}-[0-9]+$", 4, 9);
        }
        if (existeTabla(meta, catalogo, "pagos")) {
            sembrar(con, "SUBSTRING(numero_pago, 1, 12)", "pagos", "numero_pago", "^PAG-[0-9]{8}-[0-9]+$", 5, 14);
        }

        if (existeTabla(meta, catalogo, "asientos_contables")) {
            informarAsientosConAnioDistinto(con);
        }
    }

    /**
     * Inserta o sube (nunca baja) la fila de cada tipo y año con el consecutivo máximo de los números con el formato
     * vigente. {@code posAnio} y {@code posConsecutivo} son las posiciones (base 1) del año y del consecutivo.
     */
    private static void sembrar(Connection con, String expresionTipo, String tabla, String columna, String patron,
                                int posAnio, int posConsecutivo) throws SQLException {
        String sql = "INSERT INTO " + TABLA + " (tipo, anio, ultimo) "
            + "SELECT s.tipo, s.anio, s.ultimo FROM ("
            + "SELECT " + expresionTipo + " AS tipo, "
            + "CAST(SUBSTRING(" + columna + ", " + posAnio + ", 4) AS UNSIGNED) AS anio, "
            + "MAX(CAST(SUBSTRING(" + columna + ", " + posConsecutivo + ") AS UNSIGNED)) AS ultimo "
            + "FROM " + tabla + " WHERE " + columna + " REGEXP '" + patron + "' "
            + "GROUP BY 1, 2) AS s "
            + "ON DUPLICATE KEY UPDATE ultimo = GREATEST(" + TABLA + ".ultimo, s.ultimo)";
        try (Statement st = con.createStatement()) {
            int filas = st.executeUpdate(sql);
            log.info("V66: secuencia sembrada desde {}.{} ({} fila(s) afectadas)", tabla, columna, filas);
        }
    }

    private static void asegurarNumerosUnicos(Connection con, DatabaseMetaData meta, String catalogo)
            throws SQLException {
        List<String> faltantes = new ArrayList<>();
        List<String> repetidos = new ArrayList<>();
        for (String tabla : ORDEN) {
            String columna = NUMEROS.get(tabla);
            if (!existeTabla(meta, catalogo, tabla) || tieneIndiceUnico(meta, catalogo, tabla, columna)) {
                continue;
            }
            faltantes.add(tabla);
            repetidos.addAll(repetidos(con, tabla, columna));
        }
        if (!repetidos.isEmpty()) {
            throw new FlywayException("V66: hay números de documento repetidos, así que no se crea la restricción única "
                + "sobre el número. Repetidos: " + String.join("; ", repetidos)
                + ". No se cambió ningún dato; revíselos antes de volver a desplegar (ADR-081 §4).");
        }
        for (String tabla : faltantes) {
            String indice = "uk_" + tabla + "_" + NUMEROS.get(tabla);
            try (Statement st = con.createStatement()) {
                st.execute("CREATE UNIQUE INDEX " + indice + " ON " + tabla + " (" + NUMEROS.get(tabla) + ")");
            }
            log.info("V66: índice único {} creado", indice);
        }
    }

    static List<String> repetidos(Connection con, String tabla, String columna) throws SQLException {
        List<String> lista = new ArrayList<>();
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT " + columna + ", COUNT(*) FROM " + tabla
                 + " WHERE " + columna + " IS NOT NULL GROUP BY " + columna + " HAVING COUNT(*) > 1")) {
            while (rs.next()) {
                lista.add(tabla + "." + columna + " " + rs.getString(1) + " (" + rs.getLong(2) + " filas)");
            }
        }
        return lista;
    }

    private static void informarAsientosConAnioDistinto(Connection con) throws SQLException {
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM asientos_contables "
                 + "WHERE numero REGEXP '^ASI-[0-9]{4}-[0-9]+$' "
                 + "AND CAST(SUBSTRING(numero, 5, 4) AS UNSIGNED) <> YEAR(fecha)")) {
            long distintos = rs.next() ? rs.getLong(1) : 0;
            log.info("V66: {} asiento(s) con un año de número distinto al de su fecha; no se renumeran (ADR-081 §5)",
                distintos);
        }
    }

    /** Hay un índice único cuya única columna es {@code columna}. */
    static boolean tieneIndiceUnico(DatabaseMetaData meta, String catalogo, String tabla, String columna)
            throws SQLException {
        Map<String, List<String>> columnasPorIndice = new HashMap<>();
        try (ResultSet rs = meta.getIndexInfo(catalogo, null, tabla, true, false)) {
            while (rs.next()) {
                String indice = rs.getString("INDEX_NAME");
                String col = rs.getString("COLUMN_NAME");
                if (indice != null && col != null && !rs.getBoolean("NON_UNIQUE")) {
                    columnasPorIndice.computeIfAbsent(indice, k -> new ArrayList<>()).add(col);
                }
            }
        }
        return columnasPorIndice.values().stream()
            .anyMatch(cols -> cols.size() == 1 && cols.get(0).equalsIgnoreCase(columna));
    }

    private static boolean existeTabla(DatabaseMetaData meta, String catalogo, String tabla) throws SQLException {
        try (ResultSet rs = meta.getTables(catalogo, null, tabla, new String[] {"TABLE"})) {
            while (rs.next()) {
                if (tabla.equalsIgnoreCase(rs.getString("TABLE_NAME"))) {
                    return true;
                }
            }
        }
        return false;
    }
}
