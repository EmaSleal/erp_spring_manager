package api.astro.whats_orders_manager.modules.facturacion.electronica;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-078 (criterio 6, ADR-093 tarea 2a): prueba de arquitectura sobre el código fuente de producción.
 * <ul>
 *   <li>Ningún archivo Java bajo {@code modules/facturacion/electronica/} contiene {@code CALL}, {@code @Procedure},
 *       el import {@code org.springframework.data.jpa.repository.query.Procedure} ni nombres de procedimientos
 *       almacenados ({@code sp_...}).</li>
 *   <li>{@code ClienteRepository} y {@code FacturaRepository} no contienen {@code @Procedure} ni los 3 métodos/SP
 *       muertos eliminados ({@code obtenerTopClientes}/{@code sp_obtener_top_clientes},
 *       {@code obtenerVentasPorDia}/{@code sp_obtener_ventas_por_dia},
 *       {@code obtenerEstadisticasVentas}/{@code sp_obtener_estadisticas_ventas}); los únicos {@code CALL} permitidos
 *       en esos dos repositorios son los de reportes de la tarea 2b ({@code sp_obtener_clientes_nuevos_por_mes} y
 *       {@code sp_obtener_ventas_por_mes}).</li>
 * </ul>
 */
@DisplayName("T-078 — arquitectura: comprobantes electrónicos sin procedimientos almacenados y repositorios sin SP muertos")
class ComprobantesSinProcedimientosEstructuraTest {

    private static final Path FUENTES = Path.of("src/main/java/api/astro/whats_orders_manager");
    private static final Path ELECTRONICA = FUENTES.resolve("modules/facturacion/electronica");
    private static final Path CLIENTE_REPO = FUENTES.resolve("modules/cliente/repository/ClienteRepository.java");
    private static final Path FACTURA_REPO = FUENTES.resolve("modules/facturacion/repository/FacturaRepository.java");

    private static final Pattern PATRON_CALL = Pattern.compile("\\bCALL\\s+([a-zA-Z0-9_]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PATRON_CALL_PALABRA = Pattern.compile("\\bCALL\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern PATRON_PROCEDURE = Pattern.compile("@Procedure\\b|org\\.springframework\\.data\\.jpa\\.repository\\.query\\.Procedure\\b");
    private static final Pattern PATRON_NOMBRE_SP = Pattern.compile("\\bsp_[a-z0-9_]+\\b", Pattern.CASE_INSENSITIVE);

    private static final List<String> TOKENS_MUERTOS_PROHIBIDOS = List.of(
        "sp_obtener_top_clientes",
        "sp_obtener_ventas_por_dia",
        "sp_obtener_estadisticas_ventas",
        "obtenerTopClientes",
        "obtenerVentasPorDia",
        "obtenerEstadisticasVentas"
    );

    private static final Set<String> SP_PERMITIDOS_CLIENTE_2B = Set.of("sp_obtener_clientes_nuevos_por_mes");
    private static final Set<String> SP_PERMITIDOS_FACTURA_2B = Set.of("sp_obtener_ventas_por_mes");

    private static List<Path> archivosJava(Path raiz) throws IOException {
        try (Stream<Path> walk = Files.walk(raiz)) {
            return walk.filter(Files::isRegularFile)
                .filter(p -> p.toString().endsWith(".java"))
                .sorted()
                .toList();
        }
    }

    private static String leer(Path p) {
        try {
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer " + p, e);
        }
    }

    static List<String> hallazgosEnElectronica(String nombreArchivo, String codigo) {
        List<String> hallazgos = new ArrayList<>();
        if (PATRON_PROCEDURE.matcher(codigo).find()) {
            hallazgos.add(nombreArchivo + ": contiene @Procedure o su import");
        }
        if (PATRON_CALL_PALABRA.matcher(codigo).find()) {
            hallazgos.add(nombreArchivo + ": contiene CALL");
        }
        Matcher sp = PATRON_NOMBRE_SP.matcher(codigo);
        while (sp.find()) {
            hallazgos.add(nombreArchivo + ": contiene nombre de procedimiento " + sp.group());
        }
        return hallazgos;
    }

    static List<String> hallazgosEnRepositorioParcial(String nombreArchivo, String codigo, Set<String> spPermitidos) {
        List<String> hallazgos = new ArrayList<>();
        if (PATRON_PROCEDURE.matcher(codigo).find()) {
            hallazgos.add(nombreArchivo + ": contiene @Procedure o su import");
        }
        for (String token : TOKENS_MUERTOS_PROHIBIDOS) {
            if (codigo.contains(token)) {
                hallazgos.add(nombreArchivo + ": contiene referencia muerta prohibida " + token);
            }
        }
        Matcher calls = PATRON_CALL.matcher(codigo);
        while (calls.find()) {
            String nombreSp = calls.group(1);
            if (!spPermitidos.contains(nombreSp)) {
                hallazgos.add(nombreArchivo + ": contiene CALL no permitido a " + nombreSp);
            }
        }
        Matcher sps = PATRON_NOMBRE_SP.matcher(codigo);
        while (sps.find()) {
            String nombreSp = sps.group();
            if (!spPermitidos.contains(nombreSp)) {
                hallazgos.add(nombreArchivo + ": contiene nombre de procedimiento no permitido " + nombreSp);
            }
        }
        return hallazgos;
    }

    @Test
    @DisplayName("ningún archivo de modules/facturacion/electronica contiene CALL, @Procedure ni nombres sp_*")
    void electronicaSinProcedimientosAlmacenados() throws IOException {
        List<Path> archivos = archivosJava(ELECTRONICA);
        assertThat(archivos).isNotEmpty();

        List<String> violaciones = new ArrayList<>();
        for (Path archivo : archivos) {
            violaciones.addAll(hallazgosEnElectronica(ELECTRONICA.relativize(archivo).toString(), leer(archivo)));
        }
        assertThat(violaciones)
            .as("Violaciones de ADR-093 tarea 2a en modules/facturacion/electronica")
            .isEmpty();
    }

    @Test
    @DisplayName("ClienteRepository y FacturaRepository no tienen @Procedure ni los 3 métodos/SP muertos")
    void repositoriosSinMetodosMuertosNiProcedimientosNoPermitidos() {
        List<String> violaciones = new ArrayList<>();
        violaciones.addAll(hallazgosEnRepositorioParcial("ClienteRepository.java", leer(CLIENTE_REPO), SP_PERMITIDOS_CLIENTE_2B));
        violaciones.addAll(hallazgosEnRepositorioParcial("FacturaRepository.java", leer(FACTURA_REPO), SP_PERMITIDOS_FACTURA_2B));

        assertThat(violaciones)
            .as("Violaciones de ADR-093 tarea 2a en ClienteRepository y FacturaRepository")
            .isEmpty();
    }

    @Test
    @DisplayName("control negativo: los detectores atrapan CALL, @Procedure, nombres sp_* y métodos muertos")
    void controlNegativo() {
        assertThat(hallazgosEnElectronica("Repo.java",
            "@Procedure(name = \"sp_obtener_comprobante_por_clave\") Optional<X> f();")).hasSize(2);
        assertThat(hallazgosEnElectronica("Repo.java",
            "@Query(value = \"CALL sp_listar_comprobantes_por_empresa(:id, :p, :s)\", nativeQuery = true)")).hasSize(2);
        assertThat(hallazgosEnElectronica("Repo.java",
            "import org.springframework.data.jpa.repository.query.Procedure;")).hasSize(1);

        assertThat(hallazgosEnRepositorioParcial("ClienteRepository.java",
            "@Query(value = \"CALL sp_obtener_top_clientes(:limite)\", nativeQuery = true) List<Object[]> obtenerTopClientes(int limite);",
            SP_PERMITIDOS_CLIENTE_2B)).isNotEmpty();
        assertThat(hallazgosEnRepositorioParcial("FacturaRepository.java",
            "@Query(value = \"CALL sp_obtener_ventas_por_mes(:meses)\", nativeQuery = true) List<Object[]> obtenerVentasPorMes(int meses);",
            SP_PERMITIDOS_FACTURA_2B)).isEmpty();
    }
}
