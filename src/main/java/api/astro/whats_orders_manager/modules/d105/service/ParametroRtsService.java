package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.d105.dto.ParametroRtsDTO;
import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRtsCategoria;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRtsCuenta;
import api.astro.whats_orders_manager.modules.d105.model.DeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.EstadoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.repository.DeclaracionRtsRepository;
import api.astro.whats_orders_manager.modules.d105.model.RedondeoRts;
import api.astro.whats_orders_manager.modules.d105.repository.ParametroRtsRepository;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioActividadService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * Parámetros del D-105 con vigencia (T-070, ADR-075, ADR-105). Un tramo rige desde su {@code vigente_desde} hasta el día
 * anterior al del siguiente, por lo que la unicidad de {@code vigente_desde} es lo que impide los solapes.
 * {@link #vigenteEn(LocalDate)} lanza {@link ParametrosRtsNoDefinidosException} si ningún tramo cubre la fecha.
 *
 * Errores: IllegalArgumentException (400), IllegalStateException (409), NoSuchElementException (404).
 * Un tramo que ya empezó (inicio hoy o anterior) no se edita ni se borra. Crear admite cualquier inicio (incluso pasado,
 * para cargar el primer tramo cuando el contador confirme los factores). «Hoy» es el del Clock de la aplicación.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ParametroRtsService {

    public static final String MSG_FECHA = "Indique la fecha de inicio del tramo";
    public static final String MSG_FECHA_REPETIDA =
        "Ya existe un tramo de parámetros con esa fecha de inicio; un tramo rige hasta que empieza el siguiente, no se aceptan solapes";
    public static final String MSG_FACTOR_RENTA = "Indique el factor de la renta (cero o mayor)";
    public static final String MSG_BASE_CON_IVA = "Indique si la base incluye el IVA (no hay valor por defecto)";
    public static final String MSG_REDONDEO = "Indique la regla de redondeo: COLONES o CENTIMOS (no hay valor por defecto)";
    public static final String MSG_CUENTAS = "Indique al menos una cuenta de compra";
    public static final String MSG_NOTA = "La nota no puede exceder 500 caracteres";
    public static final String MSG_PASADO_EDITAR = "Un tramo que ya empezó no se edita ni se borra; se corrige con uno nuevo";
    public static final String MSG_NO_EXISTE = "El tramo no existe";
    public static final String MSG_FACTOR_FALTANTE = "Falta el factor de la categoría %s (cero o mayor)";
    public static final String MSG_IGUAL_CAT_13 =
        "El factor de %s es igual al de 13 %%; confirme de forma explícita que es correcto para guardarlo";

    private static final int LARGO_NOTA = 500;
    private static final String ENTIDAD = "ParametroRts";

    private final ParametroRtsRepository repository;
    private final DeclaracionRtsRepository declaraciones;
    private final UsuarioActividadService actividadService;
    private final Clock clock;

    /** Un tramo con su estado respecto de hoy. {@code bloqueo} es null si es editable. */
    public record TramoEstado(ParametroRts tramo, boolean vigente, boolean proximo, boolean editable, String bloqueo) {
    }

    // ── Consulta ─────────────────────────────────────────────────────────────

    /**
     * Tramo vigente en la fecha: el de mayor {@code vigente_desde} menor o igual a ella.
     *
     * @throws ParametrosRtsNoDefinidosException ningún tramo empieza en esa fecha o antes
     */
    @Transactional(readOnly = true)
    public ParametroRts vigenteEn(LocalDate fecha) {
        if (fecha == null) {
            throw new IllegalArgumentException("La fecha es obligatoria para conocer los parámetros del D-105");
        }
        return repository.findFirstByVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(fecha)
            .orElseThrow(() -> new ParametrosRtsNoDefinidosException(fecha));
    }

    /** Si algún tramo empieza después de {@code despuesDe} y no después de {@code hasta}. */
    @Transactional(readOnly = true)
    public boolean empiezaTramoEn(LocalDate despuesDe, LocalDate hasta) {
        return repository.existsByVigenteDesdeGreaterThanAndVigenteDesdeLessThanEqual(despuesDe, hasta);
    }

    /** Historial completo, del más antiguo al más reciente. */
    @Transactional(readOnly = true)
    public List<TramoEstado> historial() {
        LocalDate hoy = hoy();
        List<ParametroRts> todos = repository.findAllByOrderByVigenteDesdeAsc();
        Long idVigente = todos.stream().filter(t -> !t.getVigenteDesde().isAfter(hoy)).reduce((a, b) -> b)
            .map(ParametroRts::getId).orElse(null);
        Long idProximo = todos.stream().filter(t -> t.getVigenteDesde().isAfter(hoy)).findFirst()
            .map(ParametroRts::getId).orElse(null);
        List<TramoEstado> res = new ArrayList<>();
        for (ParametroRts t : todos) {
            boolean editable = t.getVigenteDesde().isAfter(hoy);
            res.add(new TramoEstado(t, t.getId().equals(idVigente), t.getId().equals(idProximo), editable,
                editable ? null : MSG_PASADO_EDITAR));
        }
        return res;
    }

    // ── Escritura ────────────────────────────────────────────────────────────

    /**
     * @throws IllegalArgumentException datos inválidos o factor igual al de 13 % sin confirmar (400)
     * @throws IllegalStateException    ya existe un tramo con ese inicio (409)
     */
    @Transactional
    public ParametroRts crear(ParametroRtsDTO dto, Usuario usuario) {
        Validado v = validar(dto);
        if (repository.existsByVigenteDesde(v.desde())) {
            throw new IllegalStateException(MSG_FECHA_REPETIDA);
        }
        exigirSinAfectarPresentados(null, v.desde());
        ParametroRts tramo = ParametroRts.builder().vigenteDesde(v.desde()).factorRenta(v.factorRenta())
            .baseConIva(v.baseConIva()).redondeo(v.redondeo()).nota(v.nota()).usuarioId(idDe(usuario)).fechaRegistro(LocalDateTime.now(clock)).build();
        llenarHijos(tramo, v);
        ParametroRts guardado = repository.saveAndFlush(tramo);
        auditar(usuario, "PARAMETRO_RTS_CREADO", "Parámetros del D-105 desde " + v.desde() + " registrados", guardado);
        return guardado;
    }

    /**
     * Corrige un tramo futuro (mismas validaciones que {@link #crear}); conserva la fecha de registro.
     *
     * @throws NoSuchElementException el tramo no existe (404)
     * @throws IllegalStateException  el tramo ya empezó, o el nuevo inicio ya existe (409)
     */
    @Transactional
    public ParametroRts corregir(Long id, ParametroRtsDTO dto, Usuario usuario) {
        Validado v = validar(dto);
        ParametroRts existente = repository.findWithDetalleById(id).orElseThrow(() -> new NoSuchElementException(MSG_NO_EXISTE));
        if (!existente.getVigenteDesde().isAfter(hoy())) {
            throw new IllegalStateException(MSG_PASADO_EDITAR);
        }
        boolean repetida = repository.findAllByOrderByVigenteDesdeAsc().stream()
            .anyMatch(t -> t.getVigenteDesde().equals(v.desde()) && !t.getId().equals(id));
        if (repetida) {
            throw new IllegalStateException(MSG_FECHA_REPETIDA);
        }
        exigirSinAfectarPresentados(id, v.desde());
        LocalDate anterior = existente.getVigenteDesde();
        existente.setVigenteDesde(v.desde());
        existente.setFactorRenta(v.factorRenta());
        existente.setBaseConIva(v.baseConIva());
        existente.setRedondeo(v.redondeo());
        existente.setNota(v.nota());
        existente.setUsuarioId(idDe(usuario));
        existente.getCategorias().clear();
        existente.getCuentas().clear();
        repository.flush();
        llenarHijos(existente, v);
        ParametroRts guardado = repository.saveAndFlush(existente);
        auditar(usuario, "PARAMETRO_RTS_CORREGIDO",
            "Parámetros del D-105 corregidos (inicio " + anterior + " -> " + v.desde() + ")", guardado);
        return guardado;
    }

    /**
     * @throws NoSuchElementException el tramo no existe (404)
     * @throws IllegalStateException  el tramo ya empezó (409)
     */
    @Transactional
    public void eliminar(Long id, Usuario usuario) {
        ParametroRts existente = repository.findById(id).orElseThrow(() -> new NoSuchElementException(MSG_NO_EXISTE));
        if (!existente.getVigenteDesde().isAfter(hoy())) {
            throw new IllegalStateException(MSG_PASADO_EDITAR);
        }
        repository.delete(existente);
        repository.flush();
        auditar(usuario, "PARAMETRO_RTS_ELIMINADO", "Parámetros del D-105 desde " + existente.getVigenteDesde() + " eliminados",
            existente);
    }

    // ── P-145: trimestres presentados ────────────────────────────────────────

    /**
     * Crear o corregir un tramo no puede cambiar los parámetros de un trimestre PRESENTADO o PAGADO (T-073, ADR-087 §6,
     * docs/diseno/DECLARACION_D105.md §7.1): se simula la lista de tramos con el cambio y se compara, para cada trimestre
     * presentado o pagado, el tramo que regiría en su último día con el que se congeló en la declaración. Un tramo
     * corregido que rige para ese trimestre también lo cambia (cambia su contenido aunque conserve el id). Los trimestres
     * CALCULADOS se permiten; la pantalla del D-105 avisa que hay que recalcular.
     *
     * @param idCorregido id del tramo que se corrige, o null si se crea uno nuevo
     * @param nuevoDesde  inicio del tramo nuevo o corregido
     */
    private void exigirSinAfectarPresentados(Long idCorregido, LocalDate nuevoDesde) {
        List<DeclaracionRts> presentadas = declaraciones.findByEstadoIn(
            List.of(EstadoDeclaracionRts.PRESENTADA, EstadoDeclaracionRts.PAGADA));
        if (presentadas.isEmpty()) {
            return;
        }
        record Candidato(Long id, LocalDate desde) {
        }
        List<Candidato> despues = new ArrayList<>();
        for (ParametroRts t : repository.findAllByOrderByVigenteDesdeAsc()) {
            if (!t.getId().equals(idCorregido)) {
                despues.add(new Candidato(t.getId(), t.getVigenteDesde()));
            }
        }
        despues.add(new Candidato(idCorregido, nuevoDesde));
        Set<String> afectados = new java.util.TreeSet<>();
        for (DeclaracionRts d : presentadas) {
            LocalDate hasta = YearMonth.of(d.getAnio(), d.getTrimestre() * 3).atEndOfMonth();
            Candidato aplicado = despues.stream().filter(c -> !c.desde().isAfter(hasta))
                .max(Comparator.comparing(Candidato::desde)).orElse(null);
            boolean cambia = aplicado == null || aplicado.id() == null || !aplicado.id().equals(d.getParametroRtsId())
                || (idCorregido != null && idCorregido.equals(aplicado.id()));
            if (cambia) {
                afectados.add(d.getAnio() + "-T" + d.getTrimestre());
            }
        }
        if (!afectados.isEmpty()) {
            String lista = String.join(", ", afectados);
            throw new IllegalStateException(afectados.size() == 1
                ? "El tramo cambiaría los parámetros del trimestre " + lista + ", ya presentado; registre una rectificativa"
                : "El tramo cambiaría los parámetros de los trimestres " + lista + ", ya presentados; registre una rectificativa");
        }
    }

    // ── Reglas ───────────────────────────────────────────────────────────────

    private record Validado(LocalDate desde, BigDecimal factorRenta, boolean baseConIva, RedondeoRts redondeo, String nota,
                            Set<String> cuentas, Map<CategoriaD105, BigDecimal> factores) {
    }

    private Validado validar(ParametroRtsDTO dto) {
        if (dto == null || dto.getVigenteDesde() == null) {
            throw new IllegalArgumentException(MSG_FECHA);
        }
        if (dto.getFactorRenta() == null || dto.getFactorRenta().signum() < 0) {
            throw new IllegalArgumentException(MSG_FACTOR_RENTA);
        }
        exigirPrecisionDeColumna(dto.getFactorRenta(), "El factor de renta");
        if (dto.getBaseConIva() == null) {
            throw new IllegalArgumentException(MSG_BASE_CON_IVA);
        }
        if (dto.getRedondeo() == null) {
            throw new IllegalArgumentException(MSG_REDONDEO);
        }
        Set<String> cuentas = new LinkedHashSet<>();
        if (dto.getCuentas() != null) {
            for (String c : dto.getCuentas()) {
                if (c != null && !c.isBlank()) {
                    String limpia = c.trim();
                    if (limpia.length() > 30) {
                        throw new IllegalArgumentException("El código de cuenta no puede exceder 30 caracteres: " + limpia);
                    }
                    cuentas.add(limpia);
                }
            }
        }
        if (cuentas.isEmpty()) {
            throw new IllegalArgumentException(MSG_CUENTAS);
        }
        Map<CategoriaD105, BigDecimal> factores = dto.getFactores() == null ? Map.of() : dto.getFactores();
        for (CategoriaD105 c : CategoriaD105.ordenadas()) {
            BigDecimal f = factores.get(c);
            if (f == null || f.signum() < 0) {
                throw new IllegalArgumentException(String.format(MSG_FACTOR_FALTANTE, c));
            }
            exigirPrecisionDeColumna(f, "El factor de " + c);
        }
        BigDecimal f13 = factores.get(CategoriaD105.CAT_13);
        for (CategoriaD105 c : List.of(CategoriaD105.EXENTAS, CategoriaD105.CAT_4, CategoriaD105.PROVEEDOR_RTS)) {
            if (factores.get(c).compareTo(f13) == 0) {
                if (!Boolean.TRUE.equals(dto.getConfirmarFactorIgualCat13())) {
                    throw new IllegalArgumentException(String.format(MSG_IGUAL_CAT_13, c));
                }
            }
        }
        String nota = dto.getNota() == null || dto.getNota().isBlank() ? "" : dto.getNota().trim();
        for (CategoriaD105 c : List.of(CategoriaD105.EXENTAS, CategoriaD105.CAT_4, CategoriaD105.PROVEEDOR_RTS)) {
            if (factores.get(c).compareTo(f13) == 0) {
                String frase = "Confirmado: el factor de " + c + " es igual al de 13 %.";
                if (!nota.contains(frase)) {
                    nota = nota.isEmpty() ? frase : nota + " " + frase;
                }
            }
        }
        if (nota.length() > LARGO_NOTA) {
            throw new IllegalArgumentException(MSG_NOTA);
        }
        return new Validado(dto.getVigenteDesde(), dto.getFactorRenta(), dto.getBaseConIva(), dto.getRedondeo(),
            nota.isEmpty() ? null : nota, cuentas, factores);
    }

    /** Las columnas son DECIMAL(10,6): más de 6 decimales o un valor de 10000 o más no caben y no se redondean en silencio. */
    private static void exigirPrecisionDeColumna(BigDecimal valor, String nombre) {
        BigDecimal v = valor.stripTrailingZeros();
        if (v.scale() > 6) {
            throw new IllegalArgumentException(nombre + " admite como máximo 6 decimales");
        }
        if (v.compareTo(new BigDecimal("10000")) >= 0) {
            throw new IllegalArgumentException(nombre + " debe ser menor que 10000");
        }
    }

    private static void llenarHijos(ParametroRts tramo, Validado v) {
        for (CategoriaD105 c : CategoriaD105.ordenadas()) {
            tramo.getCategorias().add(ParametroRtsCategoria.builder().parametro(tramo).categoria(c)
                .factor(v.factores().get(c)).build());
        }
        for (String codigo : v.cuentas()) {
            tramo.getCuentas().add(ParametroRtsCuenta.builder().parametro(tramo).codigoRaiz(codigo).build());
        }
    }

    private LocalDate hoy() {
        return LocalDate.now(clock);
    }

    private static Integer idDe(Usuario usuario) {
        return usuario != null ? usuario.getIdUsuario() : null;
    }

    private void auditar(Usuario usuario, String tipo, String descripcion, ParametroRts t) {
        if (usuario != null && usuario.getIdUsuario() != null) {
            actividadService.registrarActividad(usuario.getIdUsuario(), tipo, descripcion, ENTIDAD, t.getId().intValue());
        }
        log.info(descripcion);
    }
}
