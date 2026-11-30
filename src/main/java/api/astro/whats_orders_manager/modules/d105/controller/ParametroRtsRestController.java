package api.astro.whats_orders_manager.modules.d105.controller;

import api.astro.whats_orders_manager.modules.d105.dto.ParametroRtsDTO;
import api.astro.whats_orders_manager.modules.d105.dto.ParametroRtsVistaDTO;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import api.astro.whats_orders_manager.modules.d105.service.ParametroRtsService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import api.astro.whats_orders_manager.shared.dto.ResponseDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;

/**
 * Tramos de parámetros del D-105 (T-070). Crear, corregir y borrar exigen REGIMEN_PARAMETROS_RTS_GESTIONAR (solo ADMIN);
 * leer el historial también lo permite REPORTE_D105_VER. Errores: 400, 404 y 409 con el mensaje fijo del servicio.
 */
@RestController
@RequestMapping("/api/d105/parametros")
@RequiredArgsConstructor
public class ParametroRtsRestController {

    private static final String LEER = "@permisoService.tienePermisoPorCodigo(#authentication.name, 'REGIMEN_PARAMETROS_RTS_GESTIONAR') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'REPORTE_D105_VER')";
    private static final String GESTIONAR = "@permisoService.tienePermisoPorCodigo(#authentication.name, 'REGIMEN_PARAMETROS_RTS_GESTIONAR')";

    private final ParametroRtsService servicio;
    private final UsuarioService usuarioService;

    @GetMapping
    @PreAuthorize(LEER)
    public ResponseEntity<ResponseDTO> listar(Authentication authentication) {
        List<ParametroRtsVistaDTO> datos = servicio.historial().stream().map(ParametroRtsVistaDTO::de).toList();
        return ResponseEntity.ok(ResponseDTO.success("OK", datos));
    }

    @PostMapping
    @PreAuthorize(GESTIONAR)
    public ResponseEntity<ResponseDTO> crear(@RequestBody ParametroRtsDTO dto, Authentication authentication) {
        try {
            ParametroRts creado = servicio.crear(dto, resolverUsuario(authentication));
            return ResponseEntity.ok(ResponseDTO.success("Parámetros del D-105 registrados", vista(creado)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ResponseDTO.error(e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseDTO.error(e.getMessage()));
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize(GESTIONAR)
    public ResponseEntity<ResponseDTO> corregir(@PathVariable Long id, @RequestBody ParametroRtsDTO dto,
                                                Authentication authentication) {
        try {
            ParametroRts corregido = servicio.corregir(id, dto, resolverUsuario(authentication));
            return ResponseEntity.ok(ResponseDTO.success("Parámetros del D-105 corregidos", vista(corregido)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ResponseDTO.error(e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseDTO.error(e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseDTO.error(e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(GESTIONAR)
    public ResponseEntity<ResponseDTO> eliminar(@PathVariable Long id, Authentication authentication) {
        try {
            servicio.eliminar(id, resolverUsuario(authentication));
            return ResponseEntity.ok(ResponseDTO.success("Parámetros del D-105 eliminados", null));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseDTO.error(e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseDTO.error(e.getMessage()));
        }
    }

    private ParametroRtsVistaDTO vista(ParametroRts t) {
        return servicio.historial().stream().filter(e -> t.getId() != null && t.getId().equals(e.tramo().getId())).findFirst()
            .map(ParametroRtsVistaDTO::de).orElseGet(() -> ParametroRtsVistaDTO.de(t, false, false, false, null));
    }

    private Usuario resolverUsuario(Authentication authentication) {
        return usuarioService.findByEmail(authentication.getName())
            .orElseThrow(() -> new IllegalStateException("Usuario no encontrado: " + authentication.getName()));
    }
}
