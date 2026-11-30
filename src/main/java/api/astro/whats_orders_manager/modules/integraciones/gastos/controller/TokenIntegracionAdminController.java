package api.astro.whats_orders_manager.modules.integraciones.gastos.controller;

import api.astro.whats_orders_manager.modules.integraciones.gastos.service.TokenIntegracionService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import api.astro.whats_orders_manager.shared.dto.ResponseDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Administración de tokens de integración (T-071 criterio 3): solo ADMIN. Generar devuelve el token en claro una sola vez
 * (con {@code Cache-Control: no-store}); después solo se ven nombre, estado, creación y último uso. Desactivar es inmediato.
 */
@Controller
@RequiredArgsConstructor
public class TokenIntegracionAdminController {

    private final TokenIntegracionService tokenService;
    private final UsuarioService usuarioService;

    @GetMapping("/admin/integraciones")
    @PreAuthorize("hasRole('ADMIN')")
    public String pagina() {
        return "modules/integraciones/tokens";
    }

    @GetMapping("/api/admin/integraciones/tokens")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseBody
    public ResponseEntity<ResponseDTO> listar() {
        return ResponseEntity.ok(ResponseDTO.success("OK", tokenService.listar()));
    }

    @PostMapping("/api/admin/integraciones/tokens")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseBody
    public ResponseEntity<ResponseDTO> generar(@RequestBody Map<String, String> cuerpo, Authentication authentication) {
        try {
            Integer adminId = usuarioService.findByEmail(authentication.getName()).map(Usuario::getIdUsuario).orElse(null);
            TokenIntegracionService.TokenGenerado t = tokenService.generar(cuerpo == null ? null : cuerpo.get("nombre"), adminId);
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("id", t.id());
            datos.put("nombre", t.nombre());
            datos.put("token", t.token());
            return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(ResponseDTO.success("Token generado: cópielo ahora, no se vuelve a mostrar", datos));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ResponseDTO.error(e.getMessage()));
        }
    }

    @PostMapping("/api/admin/integraciones/tokens/{id}/desactivar")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseBody
    public ResponseEntity<ResponseDTO> desactivar(@PathVariable Long id) {
        try {
            tokenService.desactivar(id);
            return ResponseEntity.ok(ResponseDTO.success("Token desactivado"));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseDTO.error("Token no encontrado"));
        }
    }
}
