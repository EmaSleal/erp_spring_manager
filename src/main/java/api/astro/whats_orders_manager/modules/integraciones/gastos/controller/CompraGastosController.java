package api.astro.whats_orders_manager.modules.integraciones.gastos.controller;

import api.astro.whats_orders_manager.modules.compras.service.AdjuntoComprobante;
import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.ArchivoFacturaValidator;
import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.ValidadorContratoGastos;
import api.astro.whats_orders_manager.modules.integraciones.gastos.service.CompraGastosService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.List;
import java.util.Map;

/**
 * POST /api/integraciones/gastos/compras (contrato gastos_entradas v1, T-071). Partes {@code datos} (JSON, §3) y {@code archivo}
 * (foto opcional). Solo la alcanza el usuario técnico con el token Bearer (IntegracionGastosSecurityConfig). Orden: esquema
 * (400) → archivo (413/415) → {@link CompraGastosService} (201/200/409). Los errores no exponen detalles internos.
 */
@Slf4j
@RestController
@RequestMapping("/api/integraciones/gastos")
@RequiredArgsConstructor
public class CompraGastosController {

    private final ValidadorContratoGastos validador;
    private final ArchivoFacturaValidator archivoValidator;
    private final CompraGastosService compraGastosService;
    private final UsuarioRepository usuarioRepository;

    @PostMapping(value = "/compras", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('INTEGRACION_GASTOS_COMPRAS_CREAR')")
    public ResponseEntity<Map<String, Object>> crear(@RequestPart("datos") String datos,
                                                     @RequestPart(value = "archivo", required = false) MultipartFile archivo,
                                                     Authentication authentication) {
        ValidadorContratoGastos.Resultado v = validador.validar(datos);
        if (!v.valido()) {
            return ResponseEntity.badRequest().body(Map.of("errores", v.errores()));
        }
        AdjuntoComprobante foto;
        try {
            foto = archivoValidator.validar(archivo);
        } catch (ArchivoFacturaValidator.ArchivoRechazadoException e) {
            return ResponseEntity.status(e.getStatus()).body(Map.of("error", e.getMessage()));
        }
        Usuario tecnico = usuarioRepository.findByEmail(authentication.getName())
            .orElseThrow(() -> new AccessDeniedException("usuario técnico no encontrado"));
        CompraGastosService.Respuesta r = compraGastosService.procesar(v.solicitud(), foto, tecnico);
        return ResponseEntity.status(r.status()).body(r.cuerpo());
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<Map<String, Object>> sinParte(MissingServletRequestPartException e) {
        return ResponseEntity.badRequest().body(Map.of("errores", List.of(e.getRequestPartName() + ": obligatorio")));
    }

    @ExceptionHandler({HttpMediaTypeNotSupportedException.class, MultipartException.class})
    public ResponseEntity<Map<String, Object>> noMultipart(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("errores", List.of("la petición debe ser multipart/form-data")));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> prohibido(AccessDeniedException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "prohibido"));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> error(Exception e) {
        log.error("Error al procesar una compra de gastos_entradas", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "error_interno"));
    }
}
