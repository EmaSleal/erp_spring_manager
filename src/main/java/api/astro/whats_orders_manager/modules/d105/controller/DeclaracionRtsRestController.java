package api.astro.whats_orders_manager.modules.d105.controller;

import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionRtsDTO;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionRtsSolicitudes;
import api.astro.whats_orders_manager.modules.d105.dto.DeclaracionesRtsVistaDTO;
import api.astro.whats_orders_manager.modules.d105.service.BorradoresPendientesException;
import api.astro.whats_orders_manager.modules.d105.service.DeclaracionRtsService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Declaración D-105 del trimestre (T-072, ADR-087): consulta con REPORTE_D105_VER; toda acción exige D105_DECLARAR.
 * Errores {@code {error, message}}: 409 CONFLICTO (estado, período cerrado, parámetros), 400 VALIDACION, 404 NO_ENCONTRADA.
 */
@RestController
@RequestMapping("/api/d105/declaraciones")
@RequiredArgsConstructor
public class DeclaracionRtsRestController {

    static final String VER = "@permisoService.tienePermisoPorCodigo(#authentication.name, 'REPORTE_D105_VER')";
    static final String DECLARAR = "@permisoService.tienePermisoPorCodigo(#authentication.name, 'D105_DECLARAR')";
    static final String PERMISO_DECLARAR = "D105_DECLARAR";

    private final DeclaracionRtsService servicio;
    private final UsuarioService usuarioService;
    private final PermisoService permisoService;

    @GetMapping
    @PreAuthorize(VER)
    public DeclaracionesRtsVistaDTO consultar(@RequestParam(required = false) Integer anio,
                                              @RequestParam(required = false) Integer trimestre,
                                              Authentication authentication) {
        boolean puede = permisoService.tienePermisoPorCodigo(authentication.getName(), PERMISO_DECLARAR);
        return servicio.consultar(anio, trimestre, puede);
    }

    @PostMapping
    @PreAuthorize(DECLARAR)
    public ResponseEntity<DeclaracionRtsDTO> calcular(@RequestBody DeclaracionRtsSolicitudes.Calcular cuerpo,
                                                      Authentication authentication) {
        if (cuerpo.confirmarBorradores() == null && cuerpo.motivoBorradores() == null) {
            return ResponseEntity.status(HttpStatus.CREATED).body(servicio.calcular(cuerpo.anio(), cuerpo.trimestre(), usuario(authentication)));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(servicio.calcular(cuerpo.anio(), cuerpo.trimestre(), cuerpo.confirmarBorradores(), cuerpo.motivoBorradores(),
                usuario(authentication)));
    }

    @PostMapping("/{id}/recalcular")
    @PreAuthorize(DECLARAR)
    public DeclaracionRtsDTO recalcular(@PathVariable Long id, @RequestBody DeclaracionRtsSolicitudes.Motivo cuerpo,
                                        Authentication authentication) {
        return servicio.recalcular(id, cuerpo.motivo(), usuario(authentication));
    }

    @PostMapping("/{id}/anular")
    @PreAuthorize(DECLARAR)
    public DeclaracionRtsDTO anular(@PathVariable Long id, @RequestBody DeclaracionRtsSolicitudes.Motivo cuerpo,
                                    Authentication authentication) {
        return servicio.anular(id, cuerpo.motivo(), usuario(authentication));
    }

    @PostMapping("/{id}/presentar")
    @PreAuthorize(DECLARAR)
    public DeclaracionRtsDTO presentar(@PathVariable Long id, @RequestBody DeclaracionRtsSolicitudes.Presentar cuerpo,
                                       Authentication authentication) {
        return servicio.presentar(id, cuerpo.numeroTribu(), cuerpo.fechaPresentacion(), usuario(authentication));
    }

    @PostMapping("/{id}/pagar")
    @PreAuthorize(DECLARAR)
    public DeclaracionRtsDTO pagar(@PathVariable Long id, @RequestBody DeclaracionRtsSolicitudes.Pagar cuerpo,
                                   Authentication authentication) {
        return servicio.pagar(id, cuerpo.fechaPago(), cuerpo.cuentaOrigenCodigo(), usuario(authentication));
    }

    @PostMapping("/{id}/rectificar")
    @PreAuthorize(DECLARAR)
    public ResponseEntity<DeclaracionRtsDTO> rectificar(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(servicio.rectificar(id, usuario(authentication)));
    }

    // ── Errores ──────────────────────────────────────────────────────────────

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Map<String, String>> noAutenticado(AuthenticationException e) {
        return respuesta(HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", "Sesión no iniciada o vencida; inicie sesión de nuevo");
    }

    @ExceptionHandler(BorradoresPendientesException.class)
    ResponseEntity<Map<String, Object>> borradoresPendientes(BorradoresPendientesException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(Map.of("error", "CONFIRMAR_BORRADORES", "message", e.getMessage(), "borradores", e.getBorradores()));
    }

    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<Map<String, String>> conflicto(IllegalStateException e) {
        return respuesta(HttpStatus.CONFLICT, "CONFLICTO", e.getMessage());
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    ResponseEntity<Map<String, String>> validacion(Exception e) {
        String mensaje = e instanceof IllegalArgumentException ? e.getMessage() : "El cuerpo de la solicitud no es válido";
        return respuesta(HttpStatus.BAD_REQUEST, "VALIDACION", mensaje);
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<Map<String, String>> noEncontrada(NoSuchElementException e) {
        return respuesta(HttpStatus.NOT_FOUND, "NO_ENCONTRADA", e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> respuesta(HttpStatus estado, String error, String mensaje) {
        return ResponseEntity.status(estado).body(Map.of("error", error, "message", mensaje == null ? "" : mensaje));
    }

    private Usuario usuario(Authentication authentication) {
        return usuarioService.findByEmail(authentication.getName())
            .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("Usuario no encontrado: " + authentication.getName()));
    }
}
