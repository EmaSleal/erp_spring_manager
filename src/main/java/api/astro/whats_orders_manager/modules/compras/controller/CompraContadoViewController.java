package api.astro.whats_orders_manager.modules.compras.controller;

import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.unit.DataSize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;

/** Formulario rápido «Compra de contado» (T-058, ADR-077 §1-2): exige crear CxP y registrar pagos. Borradores del bot (T-071). */
@Controller
@RequestMapping("/compras")
@RequiredArgsConstructor
public class CompraContadoViewController {

    private final Clock clock;
    private final PermisoService permisoService;

    @Value("${app.compras.adjunto.tamano-maximo:5MB}")
    private String tamanoMaximoAdjunto;

    @GetMapping("/contado")
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_CREAR')"
        + " and @permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_REGISTRAR_PAGO')")
    public String formulario(Model model, Authentication authentication) {
        model.addAttribute("hoy", LocalDate.now(clock).toString());
        model.addAttribute("tamanoMaximoAdjunto", DataSize.parse(tamanoMaximoAdjunto).toBytes());
        return "modules/proveedores/compra-contado";
    }

    /**
     * Completar y confirmar un borrador del bot (T-071 criterio 13): el mismo formulario, precargado con el borrador y con su
     * foto; el envío va a /api/compras/borradores/{id}/confirmar. Exige además el permiso de borradores.
     */
    @GetMapping("/borradores/{id}/confirmar")
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_BORRADORES_GESTIONAR')"
        + " and @permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_CREAR')"
        + " and @permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_REGISTRAR_PAGO')")
    public String confirmarBorrador(@PathVariable Long id, Model model, Authentication authentication) {
        model.addAttribute("borradorId", id);
        return formulario(model, authentication);
    }

    /** Lista de borradores de compra con filtro por mes y estado, y su detalle con la foto (T-071 criterio 13). */
    @GetMapping("/borradores")
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_BORRADORES_GESTIONAR')")
    public String borradores(Model model, Authentication authentication) {
        model.addAttribute("mesActual", YearMonth.now(clock).toString());
        String email = authentication.getName();
        model.addAttribute("puedeConfirmar", permisoService.tienePermisoPorCodigo(email, "CUENTA_PAGAR_CREAR")
            && permisoService.tienePermisoPorCodigo(email, "CUENTA_PAGAR_REGISTRAR_PAGO"));
        return "modules/proveedores/borradores-compra";
    }
}
