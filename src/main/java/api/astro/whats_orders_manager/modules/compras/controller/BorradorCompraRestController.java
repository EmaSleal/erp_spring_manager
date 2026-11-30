package api.astro.whats_orders_manager.modules.compras.controller;

import api.astro.whats_orders_manager.modules.compras.dto.CompraContadoDTO;
import api.astro.whats_orders_manager.modules.compras.model.EstadoBorradorCompra;
import api.astro.whats_orders_manager.modules.compras.service.BorradorCompraService;
import api.astro.whats_orders_manager.modules.compras.service.BorradorNoModificableException;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.exception.PeriodoContableCerradoException;
import api.astro.whats_orders_manager.modules.contabilidad.service.ComprobanteProveedorDuplicadoException;
import api.astro.whats_orders_manager.modules.contabilidad.service.OrdenCompraNoAdmiteFacturaException;
import api.astro.whats_orders_manager.modules.contabilidad.service.ProrrataNoConfiguradaException;
import api.astro.whats_orders_manager.modules.regimen.service.RegimenNoDefinidoException;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import api.astro.whats_orders_manager.shared.dto.ResponseDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Borradores de compra del bot gastos_entradas (T-071 criterio 13). Ver, completar y descartar exigen
 * CUENTA_PAGAR_BORRADORES_GESTIONAR; confirmar exige además los permisos del formulario de compra de contado (crear CxP y
 * registrar pagos), porque crea la compra con el mismo servicio y las mismas validaciones (409/400 iguales a /api/compras/contado).
 */
@RestController
@RequestMapping("/api/compras/borradores")
@RequiredArgsConstructor
public class BorradorCompraRestController {

    private static final String PERMISO = "@permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_BORRADORES_GESTIONAR')";

    private final BorradorCompraService borradorService;
    private final UsuarioService usuarioService;
    private final Clock clock;

    @GetMapping
    @PreAuthorize(PERMISO)
    public ResponseEntity<ResponseDTO> listar(@RequestParam(required = false) String mes,
                                              @RequestParam(required = false) String estado,
                                              Authentication authentication) {
        YearMonth m;
        EstadoBorradorCompra e;
        try {
            m = mes == null || mes.isBlank() ? YearMonth.now(clock) : YearMonth.parse(mes);
            e = estado == null || estado.isBlank() ? null : EstadoBorradorCompra.valueOf(estado);
        } catch (DateTimeParseException | IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(ResponseDTO.error("Mes (AAAA-MM) o estado inválido"));
        }
        return ResponseEntity.ok(ResponseDTO.success("OK", borradorService.listar(m, e)));
    }

    @GetMapping("/{id}")
    @PreAuthorize(PERMISO)
    public ResponseEntity<ResponseDTO> detalle(@PathVariable Long id, Authentication authentication) {
        try {
            return ResponseEntity.ok(ResponseDTO.success("OK", borradorService.detalle(id)));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseDTO.error("Borrador no encontrado"));
        }
    }

    /** Foto del borrador; la ruta sale de lo guardado, nunca de la petición. Se muestra en línea, sin caché compartida. */
    @GetMapping("/{id}/foto")
    @PreAuthorize(PERMISO)
    public ResponseEntity<Resource> foto(@PathVariable Long id, Authentication authentication) {
        try {
            return borradorService.foto(id)
                .map(d -> ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(d.tipo()))
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(d.nombreOriginal(), StandardCharsets.UTF_8).build().toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                    .<Resource>body(new FileSystemResource(d.archivo())))
                .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (NoSuchElementException e) {
            return ResponseEntity.notFound().build();
        }
    }

    /** Confirma con los datos completados (parte {@code datos}, el mismo CompraContadoDTO del formulario); la foto pasa a la CxP. */
    @PostMapping(value = "/{id}/confirmar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(PERMISO
        + " and @permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_CREAR')"
        + " and @permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_REGISTRAR_PAGO')")
    public ResponseEntity<ResponseDTO> confirmar(@PathVariable Long id, @RequestPart("datos") CompraContadoDTO datos,
                                                 Authentication authentication) {
        try {
            var r = borradorService.confirmar(id, datos, usuario(authentication));
            return ResponseEntity.ok(ResponseDTO.success("Borrador confirmado: " + r.numeroCuentaPorPagar(), r));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseDTO.error(e.getMessage()));
        } catch (BorradorNoModificableException | ComprobanteProveedorDuplicadoException | ProrrataNoConfiguradaException
                 | OrdenCompraNoAdmiteFacturaException | RegimenNoDefinidoException | PeriodoContableCerradoException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseDTO.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ResponseDTO.error(e.getMessage()));
        }
    }

    @PostMapping("/{id}/descartar")
    @PreAuthorize(PERMISO)
    public ResponseEntity<ResponseDTO> descartar(@PathVariable Long id, @RequestBody(required = false) Map<String, String> cuerpo,
                                                 Authentication authentication) {
        try {
            borradorService.descartar(id, cuerpo == null ? null : cuerpo.get("motivo"), usuario(authentication));
            return ResponseEntity.ok(ResponseDTO.success("Borrador descartado"));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ResponseDTO.error(e.getMessage()));
        } catch (BorradorNoModificableException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ResponseDTO.error(e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ResponseDTO.error(e.getMessage()));
        }
    }

    private Usuario usuario(Authentication authentication) {
        return usuarioService.findByEmail(authentication.getName())
            .orElseThrow(() -> new IllegalStateException("Usuario no encontrado: " + authentication.getName()));
    }
}
