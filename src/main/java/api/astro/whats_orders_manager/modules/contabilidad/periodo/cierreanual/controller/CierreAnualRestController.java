package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.controller;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto.CierreAnualResumenDTO;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.model.CierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.service.CierreAnualService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableOperacionException;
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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * API REST del cierre anual (ADR-080 §3–5): vista previa, ejecución y reversión con motivo.
 */
@RestController
@RequestMapping("/api/contabilidad/cierre-anual")
@RequiredArgsConstructor
@Slf4j
public class CierreAnualRestController {

    private static final String PERMISO_VER =
        "@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_VER') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_REPORTES') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_CERRAR') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_REABRIR')";
    private static final String PERMISO_CERRAR =
        "@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_CERRAR')";
    private static final String PERMISO_REABRIR =
        "@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_REABRIR')";

    private final CierreAnualService cierreAnualService;
    private final UsuarioRepository usuarioRepository;

    @GetMapping("/{anio}")
    @PreAuthorize(PERMISO_VER)
    public ResponseEntity<ResponseDTO> resumen(@PathVariable int anio, Authentication authentication) {
        CierreAnualResumenDTO dto = cierreAnualService.obtenerResumen(anio);
        return ResponseEntity.ok(ResponseDTO.success("OK", dto));
    }

    @PostMapping("/{anio}/cerrar")
    @PreAuthorize(PERMISO_CERRAR)
    public ResponseEntity<ResponseDTO> cerrar(@PathVariable int anio, Authentication authentication) {
        Usuario u = resolverUsuario(authentication);
        String nombre = u != null ? u.getNombre() : authentication.getName();
        Integer usuarioId = u != null ? u.getIdUsuario() : null;
        CierreAnual cierre = cierreAnualService.cerrar(anio, usuarioId, nombre);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", cierre.getId());
        data.put("anio", cierre.getAnio());
        data.put("estado", cierre.getEstado().name());
        data.put("resultadoNeto", cierre.getResultadoNeto());
        data.put("asientoCierreId", cierre.getAsientoCierreId());
        data.put("asientoTrasladoId", cierre.getAsientoTrasladoId());
        return ResponseEntity.ok(ResponseDTO.success("Cierre anual " + anio + " ejecutado exitosamente", data));
    }

    @PostMapping("/{anio}/revertir")
    @PreAuthorize(PERMISO_REABRIR)
    public ResponseEntity<ResponseDTO> revertir(
            @PathVariable int anio,
            @RequestBody(required = false) Map<String, String> cuerpo,
            Authentication authentication) {
        String motivo = cuerpo != null ? cuerpo.get("motivo") : null;
        Usuario u = resolverUsuario(authentication);
        String nombre = u != null ? u.getNombre() : authentication.getName();
        Integer usuarioId = u != null ? u.getIdUsuario() : null;
        CierreAnual revertido = cierreAnualService.revertir(anio, motivo, usuarioId, nombre);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", revertido.getId());
        data.put("anio", revertido.getAnio());
        data.put("estado", revertido.getEstado().name());
        data.put("asientoReversionCierreId", revertido.getAsientoReversionCierreId());
        data.put("asientoReversionTrasladoId", revertido.getAsientoReversionTrasladoId());
        return ResponseEntity.ok(ResponseDTO.success("Cierre anual " + anio + " revertido exitosamente", data));
    }

    @ExceptionHandler(PeriodoContableOperacionException.class)
    public ResponseEntity<ResponseDTO> handleOperacion(PeriodoContableOperacionException e) {
        log.warn("Operación de cierre anual rechazada: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(ResponseDTO.error(e.getMessage(), e.getErrores()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ResponseDTO> handleArgumento(IllegalArgumentException e) {
        log.warn("Parámetro inválido en cierre anual: {}", e.getMessage());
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
