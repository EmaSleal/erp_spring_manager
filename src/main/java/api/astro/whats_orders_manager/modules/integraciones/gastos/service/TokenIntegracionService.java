package api.astro.whats_orders_manager.modules.integraciones.gastos.service;

import api.astro.whats_orders_manager.modules.integraciones.gastos.model.TokenIntegracion;
import api.astro.whats_orders_manager.modules.integraciones.gastos.repository.TokenIntegracionRepository;
import api.astro.whats_orders_manager.modules.seguridad.enums.Permiso;
import api.astro.whats_orders_manager.modules.seguridad.model.Rol;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.repository.PermisoRepository;
import api.astro.whats_orders_manager.modules.seguridad.repository.RolRepository;
import api.astro.whats_orders_manager.modules.seguridad.repository.UsuarioRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * Tokens de máquina del bot gastos_entradas (T-071, ADR-077 §3, ADR-086 §3).
 * <ul>
 *   <li>El token son 32 bytes de {@link SecureRandom} en base64url con el prefijo {@value #PREFIJO}; se devuelve en claro una
 *       sola vez al generarlo y solo se guarda su SHA-256 en hexadecimal.</li>
 *   <li>La validación compara el hash del token presentado con el de cada token activo con {@link MessageDigest#isEqual}
 *       (tiempo constante) y sin cortar en la primera coincidencia.</li>
 *   <li>Cada token está ligado al usuario técnico {@value #EMAIL_USUARIO_TECNICO}, que no inicia sesión web y cuyo rol
 *       {@value #ROL_TECNICO} tiene un único permiso.</li>
 * </ul>
 * Ningún método registra el token ni su hash en los logs.
 */
@Slf4j
@Service
public class TokenIntegracionService {

    public static final String PREFIJO = "erpg_";
    public static final String EMAIL_USUARIO_TECNICO = "integracion.gastos@erp.invalid";
    public static final String ROL_TECNICO = "INTEGRACION_GASTOS";
    public static final Permiso PERMISO = Permiso.INTEGRACION_GASTOS_COMPRAS_CREAR;
    static final int BYTES_TOKEN = 32;
    /** Largo máximo aceptado de un token presentado; uno más largo se rechaza sin calcular nada. */
    public static final int LARGO_MAXIMO = 128;

    /** Token recién generado: el valor en claro solo existe en este objeto. */
    public record TokenGenerado(Long id, String nombre, String token) {
        @Override
        public String toString() {
            return "TokenGenerado[id=" + id + ", nombre=" + nombre + "]";
        }
    }

    /** Resumen de un token para listar (sin hash). */
    public record TokenResumen(Long id, String nombre, boolean activo, LocalDateTime creadoEn, LocalDateTime ultimoUso,
                               LocalDateTime desactivadoEn) {
    }

    private final TokenIntegracionRepository tokenRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PermisoRepository permisoRepository;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final SecureRandom random = new SecureRandom();

    public TokenIntegracionService(TokenIntegracionRepository tokenRepository, UsuarioRepository usuarioRepository,
                                   RolRepository rolRepository, PermisoRepository permisoRepository, Clock clock,
                                   PlatformTransactionManager transactionManager) {
        this.tokenRepository = tokenRepository;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.permisoRepository = permisoRepository;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** Genera un token nuevo ligado al usuario técnico (que se crea si no existe) y devuelve el valor en claro una sola vez. */
    @Transactional
    public TokenGenerado generar(String nombre, Integer creadoPorId) {
        String n = nombre == null ? "" : nombre.trim();
        if (n.isEmpty() || n.length() > 100) {
            throw new IllegalArgumentException("El nombre del token es obligatorio (máximo 100 caracteres)");
        }
        Usuario tecnico = asegurarUsuarioTecnico();
        byte[] bytes = new byte[BYTES_TOKEN];
        random.nextBytes(bytes);
        String token = PREFIJO + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        TokenIntegracion t = tokenRepository.save(TokenIntegracion.builder()
            .nombre(n)
            .tokenHash(hashHex(token))
            .usuarioId(tecnico.getIdUsuario())
            .activo(true)
            .creadoEn(LocalDateTime.now(clock))
            .creadoPorId(creadoPorId)
            .build());
        log.info("Token de integración {} generado (id {})", n, t.getId());
        return new TokenGenerado(t.getId(), n, token);
    }

    @Transactional
    public void desactivar(Long id) {
        TokenIntegracion t = tokenRepository.findById(id).orElseThrow(() -> new NoSuchElementException("Token no encontrado"));
        if (t.isActivo()) {
            t.setActivo(false);
            t.setDesactivadoEn(LocalDateTime.now(clock));
            log.info("Token de integración {} desactivado (id {})", t.getNombre(), t.getId());
        }
    }

    @Transactional(readOnly = true)
    public List<TokenResumen> listar() {
        return tokenRepository.findAllByOrderByCreadoEnDesc().stream()
            .map(t -> new TokenResumen(t.getId(), t.getNombre(), t.isActivo(), t.getCreadoEn(), t.getUltimoUso(), t.getDesactivadoEn()))
            .toList();
    }

    /**
     * Email del usuario técnico dueño del token presentado, si el token está activo y el usuario es técnico y está activo.
     * Registra el último uso. Vacío en cualquier otro caso (sin distinguir por qué).
     */
    public Optional<String> autenticar(String presentado) {
        if (presentado == null || presentado.isEmpty() || presentado.length() > LARGO_MAXIMO) {
            return Optional.empty();
        }
        byte[] hash = hashHex(presentado).getBytes(StandardCharsets.US_ASCII);
        return tx.execute(status -> {
            TokenIntegracion encontrado = null;
            for (TokenIntegracion t : tokenRepository.findByActivoTrue()) {
                boolean igual = MessageDigest.isEqual(hash, t.getTokenHash().getBytes(StandardCharsets.US_ASCII));
                if (igual && encontrado == null) {
                    encontrado = t;
                }
            }
            if (encontrado == null) {
                return Optional.<String>empty();
            }
            Optional<Usuario> usuario = usuarioRepository.findById(encontrado.getUsuarioId())
                .filter(Usuario::esTecnico)
                .filter(u -> Boolean.TRUE.equals(u.getActivo()) && !u.estaBloqueado());
            if (usuario.isEmpty()) {
                return Optional.<String>empty();
            }
            tokenRepository.registrarUso(encontrado.getId(), LocalDateTime.now(clock));
            return Optional.of(usuario.get().getEmail());
        });
    }

    /**
     * Usuario técnico de la integración con su rol de un único permiso; lo crea si no existe (la migración V69 crea el rol y el
     * permiso en producción; en las pruebas sin Flyway se crean aquí). Sin contraseña: no puede iniciar sesión web.
     */
    @Transactional
    public Usuario asegurarUsuarioTecnico() {
        Rol rol = rolRepository.findByCodigo(ROL_TECNICO).orElseGet(() -> {
            Rol r = new Rol();
            r.setCodigo(ROL_TECNICO);
            r.setNombre("Integración gastos_entradas");
            r.setDescripcion("Rol del usuario técnico del bot gastos_entradas: solo " + PERMISO.name());
            r.setActivo(true);
            return rolRepository.save(r);
        });
        if (rol.getPermisos().stream().noneMatch(p -> PERMISO.name().equals(p.getCodigo()))) {
            permisoRepository.findByCodigo(PERMISO.name()).ifPresent(p -> {
                rol.agregarPermiso(p);
                rolRepository.save(rol);
            });
        }
        return usuarioRepository.findByEmail(EMAIL_USUARIO_TECNICO).orElseGet(() -> {
            Usuario u = new Usuario();
            u.setNombre("gastos_entradas (bot)");
            u.setEmail(EMAIL_USUARIO_TECNICO);
            u.setPassword(null);
            u.setRol(ROL_TECNICO);
            u.setRolEntity(rol);
            u.setActivo(true);
            u.setBloqueado(false);
            u.setTecnico(true);
            return usuarioRepository.save(u);
        });
    }

    public static String hashHex(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
