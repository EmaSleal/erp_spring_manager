package api.astro.whats_orders_manager.modules.regimen.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/** Subruta compatible de régimen tributario: redirige al tab unificado en /configuracion (T-056, T-060, ADR-072). */
@Controller
@RequestMapping("/configuracion/regimen-tributario")
public class RegimenTributarioViewController {

    @GetMapping
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'REGIMEN_TRIBUTARIO_GESTIONAR') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONFIG_VER')")
    public String regimenTributario(Authentication authentication) {
        return "redirect:/configuracion?tab=regimen-tributario";
    }
}
