package api.astro.whats_orders_manager.modules.rrhh.controller;

import api.astro.whats_orders_manager.modules.rrhh.model.TramoImpuestoSalario;
import api.astro.whats_orders_manager.modules.rrhh.service.ParametroCCSSService;
import api.astro.whats_orders_manager.modules.rrhh.service.ParametroNominaEmpresaService;
import api.astro.whats_orders_manager.modules.rrhh.service.SalarioMinimoService;
import api.astro.whats_orders_manager.modules.rrhh.service.TramoImpuestoSalarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.util.List;

/**
 * MVC view controller for regulatory catalogs (read-only).
 * No mutations — these catalogs are managed via Flyway migrations.
 */
@Controller
@RequestMapping("/rrhh/catalogos")
@RequiredArgsConstructor
public class CatalogoRegulatorioViewController {

    private final ParametroCCSSService parametroCCSSService;
    private final ParametroNominaEmpresaService parametroNominaEmpresaService;
    private final TramoImpuestoSalarioService tramoImpuestoSalarioService;
    private final SalarioMinimoService salarioMinimoService;
    private final Clock clock;

    @GetMapping("/parametros-ccss")
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'RRHH_VER_CATALOGO_SALARIAL')")
    public String parametrosCcss(Model model, Authentication authentication) {
        LocalDate hoy = LocalDate.now(clock);
        int anioActual = hoy.getYear();
        int anioSiguiente = anioActual + 1;

        try {
            model.addAttribute("parametroCcss",
                    parametroCCSSService.findVigenteByFecha(hoy));
        } catch (Exception e) {
            model.addAttribute("parametroCcss", null);
        }
        model.addAttribute("historial", parametroCCSSService.findAll());
        try {
            model.addAttribute("parametroNominaEmpresa",
                    parametroNominaEmpresaService.findVigenteByFecha(hoy));
        } catch (Exception e) {
            model.addAttribute("parametroNominaEmpresa", null);
        }
        model.addAttribute("historialNominaEmpresa", parametroNominaEmpresaService.findAll());

        List<TramoImpuestoSalario> tramosActuales =
                tramoImpuestoSalarioService.findByAnioVigencia(anioActual);
        boolean faltanTramosActuales = tramosActuales.isEmpty();
        boolean faltanTramosSiguiente = hoy.getMonth() == Month.DECEMBER
                && tramoImpuestoSalarioService.findByAnioVigencia(anioSiguiente).isEmpty();

        model.addAttribute("tramosActuales", tramosActuales);
        model.addAttribute("anioActual", anioActual);
        model.addAttribute("anioSiguiente", anioSiguiente);
        model.addAttribute("faltanTramosActuales", faltanTramosActuales);
        model.addAttribute("faltanTramosSiguiente", faltanTramosSiguiente);
        return "modules/rrhh/catalogos/parametros-ccss";
    }

    @GetMapping("/salarios-minimos")
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'RRHH_VER_CATALOGO_SALARIAL')")
    public String salariosMinimos(Model model, Authentication authentication) {
        model.addAttribute("salarios", salarioMinimoService.findAll());
        return "modules/rrhh/catalogos/salarios-minimos";
    }
}
