package api.astro.whats_orders_manager.modules.contabilidad.periodo.controller;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PeriodoFotoDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PeriodoHistorialDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PeriodoMensualDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.dto.PrevalidacionCierreDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableOperacionException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.PeriodoContableService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.repository.UsuarioRepository;
import api.astro.whats_orders_manager.shared.dto.ResponseDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * API REST para gestión de períodos contables mensuales: consulta anual, prevalidación,
 * cierre, reapertura con motivo, foto e historial (ADR-079).
 */
@RestController
@RequestMapping("/api/contabilidad/periodos")
@RequiredArgsConstructor
@Slf4j
public class PeriodoContableRestController {

    private static final String PERMISO_VER =
        "@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_VER') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_REPORTES') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_CERRAR') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_REABRIR')";
    private static final String PERMISO_CERRAR =
        "@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_CERRAR')";
    private static final String PERMISO_REABRIR =
        "@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_REABRIR')";

    private final PeriodoContableService periodoService;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    @GetMapping
    @PreAuthorize(PERMISO_VER)
    public ResponseEntity<ResponseDTO> listarAnio(
            @RequestParam(required = false) Integer anio,
            Authentication authentication) {
        int anioConsulta = anio != null ? anio : LocalDate.now(clock).getYear();
        List<PeriodoMensualDTO> periodos = periodoService.listarAnio(anioConsulta);
        return ResponseEntity.ok(ResponseDTO.success("OK", periodos));
    }

    @GetMapping("/{anio}/{mes}/prevalidacion")
    @PreAuthorize(PERMISO_CERRAR)
    public ResponseEntity<ResponseDTO> prevalidar(
            @PathVariable int anio,
            @PathVariable int mes,
            Authentication authentication) {
        PrevalidacionCierreDTO resultado = periodoService.prevalidarCierre(anio, mes);
        return ResponseEntity.ok(ResponseDTO.success("OK", resultado));
    }

    @PostMapping("/{anio}/{mes}/cerrar")
    @PreAuthorize(PERMISO_CERRAR)
    public ResponseEntity<ResponseDTO> cerrar(
            @PathVariable int anio,
            @PathVariable int mes,
            Authentication authentication) {
        Usuario usuario = resolverUsuario(authentication);
        String nombre = usuario != null ? usuario.getNombre() : authentication.getName();
        Integer usuarioId = usuario != null ? usuario.getIdUsuario() : null;
        PeriodoContable cerrado = periodoService.cerrarPeriodo(anio, mes, usuarioId, nombre);
        String etiqueta = PeriodoContableCerradoException.formatearPeriodo(cerrado.toYearMonth());
        return ResponseEntity.ok(ResponseDTO.success("Periodo " + etiqueta + " cerrado exitosamente", Map.of(
            "id", cerrado.getId(), "anio", cerrado.getAnio(), "mes", cerrado.getMes(),
            "estado", cerrado.getEstado().name())));
    }

    @PostMapping("/{anio}/{mes}/reabrir")
    @PreAuthorize(PERMISO_REABRIR)
    public ResponseEntity<ResponseDTO> reabrir(
            @PathVariable int anio,
            @PathVariable int mes,
            @RequestBody(required = false) Map<String, String> cuerpo,
            Authentication authentication) {
        String motivo = cuerpo != null ? cuerpo.get("motivo") : null;
        Usuario usuario = resolverUsuario(authentication);
        String nombre = usuario != null ? usuario.getNombre() : authentication.getName();
        Integer usuarioId = usuario != null ? usuario.getIdUsuario() : null;
        PeriodoContable reabierto = periodoService.reabrirPeriodo(anio, mes, motivo, usuarioId, nombre);
        String etiqueta = PeriodoContableCerradoException.formatearPeriodo(reabierto.toYearMonth());
        return ResponseEntity.ok(ResponseDTO.success("Periodo " + etiqueta + " reabierto exitosamente", Map.of(
            "id", reabierto.getId(), "anio", reabierto.getAnio(), "mes", reabierto.getMes(),
            "estado", reabierto.getEstado().name())));
    }

    @GetMapping("/{anio}/{mes}/foto")
    @PreAuthorize(PERMISO_VER)
    public ResponseEntity<ResponseDTO> foto(
            @PathVariable int anio,
            @PathVariable int mes,
            Authentication authentication) {
        List<PeriodoFotoDTO> filas = periodoService.obtenerFoto(anio, mes);
        return ResponseEntity.ok(ResponseDTO.success("OK", filas));
    }

    @GetMapping("/{anio}/{mes}/historial")
    @PreAuthorize(PERMISO_VER)
    public ResponseEntity<ResponseDTO> historialPeriodo(
            @PathVariable int anio,
            @PathVariable int mes,
            Authentication authentication) {
        List<PeriodoHistorialDTO> filas = periodoService.obtenerHistorial(anio, mes);
        return ResponseEntity.ok(ResponseDTO.success("OK", filas));
    }

    @GetMapping("/historial")
    @PreAuthorize(PERMISO_VER)
    public ResponseEntity<ResponseDTO> historialGeneral(Authentication authentication) {
        List<PeriodoHistorialDTO> filas = periodoService.obtenerHistorialGeneral();
        return ResponseEntity.ok(ResponseDTO.success("OK", filas));
    }

    @ExceptionHandler(PeriodoContableOperacionException.class)
    public ResponseEntity<ResponseDTO> handleOperacion(PeriodoContableOperacionException e) {
        log.warn("Operación de período rechazada: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(ResponseDTO.error(e.getMessage(), e.getErrores()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ResponseDTO> handleArgumento(IllegalArgumentException e) {
        log.warn("Parámetro inválido en período contable: {}", e.getMessage());
        return ResponseEntity.badRequest().body(ResponseDTO.error(e.getMessage()));
    }

    private Usuario resolverUsuario(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        String nombre = authentication.getName();
        return usuarioRepository.findByEmail(nombre)
            .or(() -> usuarioRepository.findByNombre(nombre))
            .orElse(null);
    }
}
