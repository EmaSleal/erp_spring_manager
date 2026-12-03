package api.astro.whats_orders_manager;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * T-074 (ADR-090): ratchet on source file size. Pure JUnit, no Spring context, no git (works on a {@code git archive}
 * copy without .git).
 *
 * Scope: .java in src/main/java, .html in src/main/resources/templates, .js in src/main/resources/static.
 * Excluded (constants below): .sql, third-party libraries (vendor/ or lib/ folders under static, *.min.js),
 * target/ and node_modules/.
 *
 * Line counting is exactly {@code wc -l}: the number of '\n' bytes. A last line without a trailing newline is NOT
 * counted (the file is read as bytes; lines are never decoded).
 *
 * Baseline (src/test/resources/estructura/linea-base.tsv): one row per file above UMBRAL lines, "relative/path" TAB
 * "lines", sorted by path in byte order (LC_ALL=C sort); '#' comments and blank lines allowed. Rules:
 * (a) a file outside the baseline above UMBRAL + MARGEN fails; (b) a baseline file above its value + MARGEN fails;
 * (c) a baseline file below its value fails (update the row down); (d) a baseline row for a missing file or a file with
 * UMBRAL lines or fewer fails (remove the row); (e) malformed rows, duplicated paths and unsorted rows fail.
 * The baseline is never edited to add rows or raise values.
 */
@DisplayName("T-074 — ADR-090: trinquete de tamaño de archivos de código")
class EstructuraArchivosTest {

    static final int UMBRAL = 500;
    static final int MARGEN = 50;

    static final String RUTA_LINEA_BASE = "src/test/resources/estructura/linea-base.tsv";

    /** Scanned roots (relative to the project root) and the extension each one counts. */
    static final Map<String, String> RAICES = new TreeMap<>(Map.of(
            "src/main/java", ".java",
            "src/main/resources/templates", ".html",
            "src/main/resources/static", ".js"));

    /** Directory names skipped anywhere. */
    static final Set<String> DIRECTORIOS_EXCLUIDOS = Set.of("target", "node_modules");
    /** Directory names skipped only under src/main/resources/static (third-party libraries). */
    static final Set<String> DIRECTORIOS_LIBRERIAS_STATIC = Set.of("vendor", "lib");
    static final String RAIZ_STATIC = "src/main/resources/static";
    static final String SUFIJO_MINIFICADO = ".min.js";

    // ---------------------------------------------------------------- real project

    @Test
    @DisplayName("el proyecto cumple la línea base de tamaño de archivos")
    void proyectoCumpleLaLineaBase() throws IOException {
        Path raiz = raizDelProyecto();
        List<String> base = Files.readAllLines(raiz.resolve(RUTA_LINEA_BASE), StandardCharsets.UTF_8);
        List<String> incumplimientos = evaluar(raiz, base);
        assertThat(incumplimientos)
                .as("Incumplimientos de ADR-090 (la línea base solo baja, nunca se edita para agregar filas o subir "
                        + "valores; la lógica nueva va en otro archivo o se compensa dentro del mismo):%n%s",
                        String.join(System.lineSeparator(), incumplimientos))
                .isEmpty();
    }

    private static Path raizDelProyecto() {
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (Files.exists(p.resolve("pom.xml"))) {
                return p;
            }
        }
        throw new AssertionError("No se encontró pom.xml subiendo desde " + dir);
    }

    // ---------------------------------------------------------------- evaluation (pure)

    /** Returns every violation (empty when everything complies), sorted by path then message. */
    static List<String> evaluar(Path raiz, List<String> lineasBase) throws IOException {
        List<String> out = new ArrayList<>();
        Map<String, Integer> base = new HashMap<>();
        String previa = null;
        int n = 0;
        for (String cruda : lineasBase) {
            n++;
            String linea = cruda.strip();
            if (linea.isEmpty() || linea.startsWith("#")) {
                continue;
            }
            String[] partes = cruda.split("\t", -1);
            Integer valor = null;
            if (partes.length == 2 && !partes[0].isBlank() && partes[1].matches("[0-9]{1,9}")) {
                valor = Integer.parseInt(partes[1]);
            }
            if (valor == null || !partes[0].equals(partes[0].strip())) {
                out.add("línea base, fila " + n + ": fila mal formada «" + cruda
                        + "» (se espera «ruta/relativa<TAB>líneas»). Acción: corregir o quitar la fila.");
                continue;
            }
            String ruta = partes[0];
            if (base.containsKey(ruta)) {
                out.add("línea base, fila " + n + ": ruta repetida " + ruta + ". Acción: quitar la fila duplicada.");
                continue;
            }
            if (previa != null && compararBytes(previa, ruta) > 0) {
                out.add("línea base, fila " + n + ": " + ruta + " no está ordenada por ruta (después de " + previa
                        + "). Acción: ordenar la línea base (LC_ALL=C sort).");
            }
            previa = ruta;
            base.put(ruta, valor);
        }

        Map<String, Integer> reales = contarArchivos(raiz);
        for (Map.Entry<String, Integer> e : reales.entrySet()) {
            String ruta = e.getKey();
            int lineas = e.getValue();
            Integer registrado = base.get(ruta);
            if (registrado == null) {
                if (lineas > UMBRAL + MARGEN) {
                    out.add(ruta + ": " + lineas + " líneas, fuera de la línea base; límite " + (UMBRAL + MARGEN)
                            + " (UMBRAL " + UMBRAL + " + MARGEN " + MARGEN + "). Acción: poner la lógica nueva en "
                            + "otro archivo o compensar dentro del mismo; no agregar filas a la línea base.");
                }
            } else if (lineas > registrado + MARGEN) {
                out.add(ruta + ": " + lineas + " líneas, valor registrado " + registrado + ", límite "
                        + (registrado + MARGEN) + " (valor + MARGEN " + MARGEN + "). Acción: reducir el archivo o "
                        + "mover la lógica nueva a otro archivo; no subir el valor de la línea base.");
            } else if (lineas < registrado && lineas > UMBRAL) {
                out.add(ruta + ": " + lineas + " líneas, valor registrado " + registrado + ", límite "
                        + (registrado + MARGEN) + ". Acción: actualizar la fila de la línea base a " + lineas + ".");
            }
        }
        for (Map.Entry<String, Integer> e : base.entrySet()) {
            String ruta = e.getKey();
            Integer lineas = reales.get(ruta);
            if (lineas == null) {
                if (!Files.exists(raiz.resolve(ruta))) {
                    out.add(ruta + ": la línea base registra " + e.getValue() + " líneas pero el archivo no existe "
                            + "(o está fuera del alcance). Acción: quitar la fila de la línea base.");
                } else {
                    out.add(ruta + ": la línea base registra " + e.getValue() + " líneas pero el archivo está fuera "
                            + "del alcance o excluido. Acción: quitar la fila de la línea base.");
                }
            } else if (lineas <= UMBRAL) {
                out.add(ruta + ": " + lineas + " líneas, valor registrado " + e.getValue() + "; ya no supera "
                        + UMBRAL + ". Acción: quitar la fila de la línea base.");
            }
        }
        out.sort(String::compareTo);
        return out;
    }

    /** Path (with '/') to physical line count (wc -l) of every in-scope file. */
    static Map<String, Integer> contarArchivos(Path raiz) throws IOException {
        Map<String, Integer> res = new TreeMap<>();
        for (Map.Entry<String, String> raizAlcance : RAICES.entrySet()) {
            Path base = raiz.resolve(raizAlcance.getKey());
            if (!Files.isDirectory(base)) {
                continue;
            }
            boolean esStatic = raizAlcance.getKey().equals(RAIZ_STATIC);
            List<Path> archivos = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(base)) {
                walk.filter(Files::isRegularFile).forEach(archivos::add);
            }
            for (Path f : archivos) {
                Path rel = base.relativize(f);
                if (!f.getFileName().toString().endsWith(raizAlcance.getValue())) {
                    continue;
                }
                if (f.getFileName().toString().endsWith(SUFIJO_MINIFICADO)) {
                    continue;
                }
                boolean excluido = false;
                for (int i = 0; i < rel.getNameCount() - 1; i++) {
                    String d = rel.getName(i).toString();
                    if (DIRECTORIOS_EXCLUIDOS.contains(d) || (esStatic && DIRECTORIOS_LIBRERIAS_STATIC.contains(d))) {
                        excluido = true;
                    }
                }
                if (!excluido) {
                    res.put(raiz.relativize(f).toString().replace('\\', '/'), contarSaltos(f));
                }
            }
        }
        return res;
    }

    /** wc -l: number of '\n' bytes. */
    static int contarSaltos(Path f) throws IOException {
        int n = 0;
        byte[] buf = new byte[65536];
        try (InputStream in = Files.newInputStream(f)) {
            int r;
            while ((r = in.read(buf)) > 0) {
                for (int i = 0; i < r; i++) {
                    if (buf[i] == '\n') {
                        n++;
                    }
                }
            }
        }
        return n;
    }

    private static int compararBytes(String a, String b) {
        return java.util.Arrays.compareUnsigned(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    // ---------------------------------------------------------------- synthetic cases

    @TempDir
    Path tmp;

    private void archivo(String ruta, int lineas) throws IOException {
        Path p = tmp.resolve(ruta);
        Files.createDirectories(p.getParent());
        Files.writeString(p, "x\n".repeat(lineas));
    }

    private static final String NUEVO = "src/main/java/a/Nuevo.java";
    private static final String BASE = "src/main/java/a/Grande.java";

    @Test
    @DisplayName("(a) archivo nuevo: 551 líneas falla, 550 pasa")
    void archivoNuevo() throws IOException {
        archivo(NUEVO, 550);
        assertThat(evaluar(tmp, List.of())).isEmpty();
        archivo(NUEVO, 551);
        assertThat(evaluar(tmp, List.of())).containsExactly(
                NUEVO + ": 551 líneas, fuera de la línea base; límite 550 (UMBRAL 500 + MARGEN 50). Acción: poner la "
                        + "lógica nueva en otro archivo o compensar dentro del mismo; no agregar filas a la línea base.");
    }

    @Test
    @DisplayName("(b) archivo de la línea base con valor 800: 851 falla, 850 pasa")
    void archivoDeLineaBase() throws IOException {
        List<String> base = List.of(BASE + "\t800");
        archivo(BASE, 850);
        assertThat(evaluar(tmp, base)).isEmpty();
        archivo(BASE, 851);
        assertThat(evaluar(tmp, base)).containsExactly(
                BASE + ": 851 líneas, valor registrado 800, límite 850 (valor + MARGEN 50). Acción: reducir el "
                        + "archivo o mover la lógica nueva a otro archivo; no subir el valor de la línea base.");
    }

    @Test
    @DisplayName("(c) archivo con valor 800 y 799 líneas: pide actualizar a 799")
    void archivoPorDebajoDelValor() throws IOException {
        archivo(BASE, 799);
        assertThat(evaluar(tmp, List.of(BASE + "\t800"))).containsExactly(
                BASE + ": 799 líneas, valor registrado 800, límite 850. Acción: actualizar la fila de la línea base "
                        + "a 799.");
    }

    @Test
    @DisplayName("(d) fila de archivo inexistente o de archivo de 500 líneas: pide quitar la fila")
    void filaObsoleta() throws IOException {
        assertThat(evaluar(tmp, List.of(BASE + "\t800"))).containsExactly(
                BASE + ": la línea base registra 800 líneas pero el archivo no existe (o está fuera del alcance). "
                        + "Acción: quitar la fila de la línea base.");
        archivo(BASE, 500);
        assertThat(evaluar(tmp, List.of(BASE + "\t800"))).containsExactly(
                BASE + ": 500 líneas, valor registrado 800; ya no supera 500. Acción: quitar la fila de la línea "
                        + "base.");
    }

    @Test
    @DisplayName("(e) fila mal formada, ruta repetida y filas desordenadas fallan; comentarios y vacías se ignoran")
    void filasInvalidas() throws IOException {
        archivo(BASE, 800);
        assertThat(evaluar(tmp, List.of("# comentario", "", BASE + "\t800", "sin-tab 800", BASE + "\t800")))
                .containsExactly(
                        "línea base, fila 4: fila mal formada «sin-tab 800» (se espera «ruta/relativa<TAB>líneas»). "
                                + "Acción: corregir o quitar la fila.",
                        "línea base, fila 5: ruta repetida " + BASE + ". Acción: quitar la fila duplicada.");
        archivo("src/main/java/a/Otro.java", 600);
        assertThat(evaluar(tmp, List.of("src/main/java/a/Otro.java\t600", BASE + "\t800"))).containsExactly(
                "línea base, fila 2: " + BASE + " no está ordenada por ruta (después de src/main/java/a/Otro.java"
                        + "). Acción: ordenar la línea base (LC_ALL=C sort).");
    }

    @Test
    @DisplayName("(f) .sql, *.min.js, vendor/, lib/ bajo static y target/ se ignoran")
    void exclusiones() throws IOException {
        archivo("src/main/resources/db/migration/V1__x.sql", 2000);
        archivo("src/main/resources/static/shared/js/app.min.js", 2000);
        archivo("src/main/resources/static/vendor/jquery.js", 2000);
        archivo("src/main/resources/static/shared/lib/x.js", 2000);
        archivo("target/classes/static/y.js", 2000);
        archivo("src/main/java/target/Z.java", 2000);
        archivo("src/main/resources/templates/node_modules/z.html", 2000);
        assertThat(evaluar(tmp, List.of())).isEmpty();
        assertThat(contarArchivos(tmp)).isEmpty();
    }

    @Test
    @DisplayName("wc -l: la última línea sin salto no se cuenta")
    void ultimaLineaSinSalto() throws IOException {
        Path p = tmp.resolve("f.txt");
        Files.writeString(p, "a\nb\nc");
        assertThat(contarSaltos(p)).isEqualTo(2);
    }

    @Test
    @DisplayName("(g) con varios incumplimientos el mensaje los lista todos")
    void variosIncumplimientos() throws IOException {
        archivo(NUEVO, 560);
        archivo(BASE, 900);
        archivo("src/main/resources/templates/t.html", 700);
        List<String> res = evaluar(tmp, List.of("src/main/java/a/Falta.java\t600", BASE + "\t800"));
        assertThat(res).hasSize(4);
        assertThat(res).anyMatch(s -> s.startsWith(NUEVO + ": 560 líneas"));
        assertThat(res).anyMatch(s -> s.startsWith(BASE + ": 900 líneas, valor registrado 800, límite 850"));
        assertThat(res).anyMatch(s -> s.startsWith("src/main/resources/templates/t.html: 700 líneas"));
        assertThat(res).anyMatch(s -> s.startsWith("src/main/java/a/Falta.java: la línea base registra 600"));
    }
}
