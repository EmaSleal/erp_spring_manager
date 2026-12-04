package db.migration;

import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * T-077 (ADR-092, ADR-093, P-142): numeración interna de facturas con bloqueo de fila sobre {@code secuencias_documento}.
 *
 * <ol>
 *   <li>Verifica antes de tocar el esquema que no existan filas en {@code factura} con {@code numero_factura IS NULL} ni
 *       números repetidos; si las hay, aborta con un mensaje claro listándolas.</li>
 *   <li>Marca {@code factura.numero_factura} como {@code NOT NULL} (preservando su tipo de columna).</li>
 *   <li>Asegura la restricción única explícita {@code uk_factura_numero_factura} sobre {@code factura (numero_factura)}
 *       ANTES de eliminar cualquier índice único autogenerado (p. ej. {@code UKq4rschxwntd1d2yt1heie7l5j}), sin dejar
 *       ningún instante sin unicidad.</li>
 *   <li>Siembra {@code secuencias_documento (tipo='FAC', anio=0)} con
 *       {@code GREATEST(numero_actual - 1, máximo consecutivo ya emitido con la serie y formato activos, 0)}.
 *       Los números con otro formato (p. ej. {@code FA01-00033}) se ignoran sin fallar y quedan registrados en el log.</li>
 * </ol>
 * Idempotente: una segunda ejecución no cambia nada ni retrocede una secuencia que ya avanzó.
 */
public class V73__numeracion_interna_facturas extends BaseJavaMigration {

    private static final Logger log = LoggerFactory.getLogger(V73__numeracion_interna_facturas.class);

    static final String TABLA_FACTURA = "factura";
    static final String COLUMNA_NUMERO = "numero_factura";
    static final String INDICE_UNICO = "uk_factura_numero_factura";
    static final String TABLA_SECUENCIAS = "secuencias_documento";
    static final String TIPO_FACTURA_INTERNA = "FAC";
    static final int ANIO_CONTINUO = 0;

    @Override
    public void migrate(Context context) throws Exception {
        aplicar(context.getConnection());
    }

    static void aplicar(Connection con) throws SQLException {
        DatabaseMetaData meta = con.getMetaData();
        String catalogo = con.getCatalog();

        if (!existeTabla(meta, catalogo, TABLA_FACTURA)) {
            log.info("V73: no existe {}; nada que hacer", TABLA_FACTURA);
            return;
        }

        // 1. Validaciones previas: ante cualquier dato inválido se detiene sin modificar el esquema
        List<String> nulos = facturasConNumeroNulo(con);
        if (!nulos.isEmpty()) {
            throw new FlywayException("V73: hay " + nulos.size() + " factura(s) con numero_factura NULL (id_factura: "
                + String.join(", ", nulos) + "); no se puede marcar NOT NULL ni sembrar la secuencia. "
                + "Corríjalas antes de volver a desplegar.");
        }

        List<String> repetidos = facturasRepetidas(con);
        if (!repetidos.isEmpty()) {
            throw new FlywayException("V73: hay números de factura repetidos en " + TABLA_FACTURA + "." + COLUMNA_NUMERO
                + ", así que no se crea la restricción única " + INDICE_UNICO + ". Repetidos: "
                + String.join("; ", repetidos) + ". Corríjalos antes de volver a desplegar.");
        }

        // 2. Asegurar numero_factura NOT NULL preservando el tipo de columna actual
        asegurarNumeroFacturaNotNull(con);

        // 3. Crear primero el índice único con nombre explícito y luego retirar los autogenerados (cero ventana sin unicidad)
        asegurarIndiceUnicoExplicito(con, meta, catalogo);

        // 4. Asegurar tabla secuencias_documento y sembrar ('FAC', 0)
        asegurarTablaSecuencias(con);
        sembrarSecuenciaFacturas(con, meta, catalogo);
    }

    private static List<String> facturasConNumeroNulo(Connection con) throws SQLException {
        List<String> ids = new ArrayList<>();
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery(
                 "SELECT id_factura FROM " + TABLA_FACTURA + " WHERE " + COLUMNA_NUMERO + " IS NULL ORDER BY id_factura")) {
            while (rs.next()) {
                ids.add(String.valueOf(rs.getObject(1)));
            }
        }
        return ids;
    }

    private static List<String> facturasRepetidas(Connection con) throws SQLException {
        List<String> lista = new ArrayList<>();
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT " + COLUMNA_NUMERO + ", COUNT(*) FROM " + TABLA_FACTURA
                 + " GROUP BY " + COLUMNA_NUMERO + " HAVING COUNT(*) > 1 ORDER BY " + COLUMNA_NUMERO)) {
            while (rs.next()) {
                lista.add(rs.getString(1) + " (" + rs.getLong(2) + " filas)");
            }
        }
        return lista;
    }

    private static void asegurarNumeroFacturaNotNull(Connection con) throws SQLException {
        String columnType = "varchar(50)";
        boolean nullable = true;
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT column_type, is_nullable FROM information_schema.columns "
                    + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?")) {
            ps.setString(1, TABLA_FACTURA);
            ps.setString(2, COLUMNA_NUMERO);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String tipo = rs.getString(1);
                    if (tipo != null && !tipo.isBlank()) {
                        columnType = tipo;
                    }
                    nullable = "YES".equalsIgnoreCase(rs.getString(2));
                }
            }
        }
        if (nullable) {
            try (Statement st = con.createStatement()) {
                st.execute("ALTER TABLE " + TABLA_FACTURA + " MODIFY COLUMN " + COLUMNA_NUMERO + " " + columnType + " NOT NULL");
            }
            log.info("V73: columna {}.{} marcada NOT NULL ({})", TABLA_FACTURA, COLUMNA_NUMERO, columnType);
        }
    }

    private static void asegurarIndiceUnicoExplicito(Connection con, DatabaseMetaData meta, String catalogo)
            throws SQLException {
        List<String> indicesUnicosSobreNumero = indicesUnicosDeColumna(meta, catalogo, TABLA_FACTURA, COLUMNA_NUMERO);
        boolean existeExplicito = indicesUnicosSobreNumero.stream().anyMatch(n -> INDICE_UNICO.equalsIgnoreCase(n));

        if (!existeExplicito) {
            try (Statement st = con.createStatement()) {
                st.execute("ALTER TABLE " + TABLA_FACTURA + " ADD CONSTRAINT " + INDICE_UNICO
                    + " UNIQUE (" + COLUMNA_NUMERO + ")");
            }
            log.info("V73: restricción única {} creada sobre {}.{}", INDICE_UNICO, TABLA_FACTURA, COLUMNA_NUMERO);
        }

        for (String antiguo : indicesUnicosSobreNumero) {
            if (!INDICE_UNICO.equalsIgnoreCase(antiguo)) {
                try (Statement st = con.createStatement()) {
                    st.execute("ALTER TABLE " + TABLA_FACTURA + " DROP INDEX `" + antiguo.replace("`", "``") + "`");
                }
                log.info("V73: índice único previo {} retirado tras asegurar {}", antiguo, INDICE_UNICO);
            }
        }
    }

    private static void asegurarTablaSecuencias(Connection con) throws SQLException {
        try (Statement st = con.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS " + TABLA_SECUENCIAS + " ("
                + "tipo VARCHAR(30) NOT NULL, "
                + "anio INT NOT NULL, "
                + "ultimo INT NOT NULL, "
                + "PRIMARY KEY (tipo, anio)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        }
    }

    private static void sembrarSecuenciaFacturas(Connection con, DatabaseMetaData meta, String catalogo)
            throws SQLException {
        ConfigActiva config = leerConfiguracionActiva(con, meta, catalogo);
        int desdeConfig = Math.max(config.numeroActual - 1, 0);

        Pattern patron = compilarPatronSerieActiva(config.serie, config.prefijo, config.formato);
        int maxEmitido = 0;
        int ignorados = 0;
        List<String> muestraIgnorados = new ArrayList<>();

        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT " + COLUMNA_NUMERO + " FROM " + TABLA_FACTURA)) {
            while (rs.next()) {
                String numero = rs.getString(1);
                if (numero == null) {
                    continue;
                }
                Matcher m = patron != null ? patron.matcher(numero) : null;
                if (m != null && m.matches()) {
                    try {
                        int valor = Integer.parseInt(m.group(1));
                        if (valor > maxEmitido) {
                            maxEmitido = valor;
                        }
                    } catch (NumberFormatException e) {
                        ignorados++;
                        if (muestraIgnorados.size() < 5) {
                            muestraIgnorados.add(numero);
                        }
                    }
                } else {
                    ignorados++;
                    if (muestraIgnorados.size() < 5) {
                        muestraIgnorados.add(numero);
                    }
                }
            }
        }

        int ultimo = Math.max(0, Math.max(desdeConfig, maxEmitido));
        try (PreparedStatement ps = con.prepareStatement(
                "INSERT INTO " + TABLA_SECUENCIAS + " (tipo, anio, ultimo) VALUES (?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE ultimo = GREATEST(ultimo, ?)")) {
            ps.setString(1, TIPO_FACTURA_INTERNA);
            ps.setInt(2, ANIO_CONTINUO);
            ps.setInt(3, ultimo);
            ps.setInt(4, ultimo);
            ps.executeUpdate();
        }

        log.info("V73: secuencia ({}, {}) sembrada con ultimo={} (numero_actual={}, maxEmitido={}, serie='{}', "
                + "formato='{}', otroFormatoIgnorados={}{})",
            TIPO_FACTURA_INTERNA, ANIO_CONTINUO, ultimo, config.numeroActual, maxEmitido, config.serie, config.formato,
            ignorados, muestraIgnorados.isEmpty() ? "" : ", muestra=" + muestraIgnorados);
    }

    static Pattern compilarPatronSerieActiva(String serie, String prefijo, String formato) {
        String plantilla = (formato == null || formato.isBlank()) ? "{serie}-{numero}" : formato;
        String sustituida = plantilla
            .replace("{serie}", serie != null ? serie : "")
            .replace("{prefijo}", prefijo != null ? prefijo : "");
        int pos = sustituida.indexOf("{numero}");
        if (pos < 0) {
            return null;
        }
        String antes = sustituida.substring(0, pos);
        String despues = sustituida.substring(pos + "{numero}".length());
        return Pattern.compile("^" + Pattern.quote(antes) + "([0-9]+)" + Pattern.quote(despues) + "$");
    }

    private static ConfigActiva leerConfiguracionActiva(Connection con, DatabaseMetaData meta, String catalogo)
            throws SQLException {
        if (!existeTabla(meta, catalogo, "configuracion_facturacion")) {
            return new ConfigActiva("F001", "", "{serie}-{numero}", 1);
        }
        try (Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT serie_factura, prefijo_factura, formato_numero, numero_actual "
                 + "FROM configuracion_facturacion WHERE activo = TRUE ORDER BY id LIMIT 1")) {
            if (rs.next()) {
                String serie = rs.getString(1) != null ? rs.getString(1) : "";
                String prefijo = rs.getString(2) != null ? rs.getString(2) : "";
                String formato = rs.getString(3) != null && !rs.getString(3).isBlank() ? rs.getString(3) : "{serie}-{numero}";
                int numeroActual = rs.getObject(4) != null ? rs.getInt(4) : 1;
                return new ConfigActiva(serie, prefijo, formato, numeroActual);
            }
        }
        return new ConfigActiva("F001", "", "{serie}-{numero}", 1);
    }

    private static List<String> indicesUnicosDeColumna(DatabaseMetaData meta, String catalogo, String tabla,
                                                       String columna) throws SQLException {
        Map<String, List<String>> columnasPorIndice = new LinkedHashMap<>();
        try (ResultSet rs = meta.getIndexInfo(catalogo, null, tabla, true, false)) {
            while (rs.next()) {
                String indice = rs.getString("INDEX_NAME");
                String col = rs.getString("COLUMN_NAME");
                if (indice != null && col != null && !rs.getBoolean("NON_UNIQUE") && !"PRIMARY".equalsIgnoreCase(indice)) {
                    columnasPorIndice.computeIfAbsent(indice, k -> new ArrayList<>()).add(col);
                }
            }
        }
        List<String> resultado = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : columnasPorIndice.entrySet()) {
            List<String> cols = entry.getValue();
            if (cols.size() == 1 && cols.get(0).equalsIgnoreCase(columna)) {
                resultado.add(entry.getKey());
            }
        }
        return resultado;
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

    private record ConfigActiva(String serie, String prefijo, String formato, int numeroActual) {
    }
}
