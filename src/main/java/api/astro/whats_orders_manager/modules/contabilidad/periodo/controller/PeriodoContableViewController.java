package api.astro.whats_orders_manager.modules.contabilidad.periodo.controller;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.service.CierreAnualService;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.PeriodoContableService;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.shared.service.MonedaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Vista MVC de períodos contables y cierre mensual en {@code /contabilidad/periodos} (ADR-079 §8).
 */
@Controller
@RequestMapping("/contabilidad/periodos")
public class PeriodoContableViewController {

    private static final String PERMISO_VER =
        "@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_VER') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_REPORTES') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_CERRAR') "
        + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_PERIODO_REABRIR')";

    private final PeriodoContableService periodoService;
    private final PermisoService permisoService;
    private final MonedaService monedaService;
    private final Clock clock;
    private final CierreAnualService cierreAnualService;

    @Autowired
    public PeriodoContableViewController(
            PeriodoContableService periodoService,
            PermisoService permisoService,
            MonedaService monedaService,
            Clock clock,
            CierreAnualService cierreAnualService) {
        this.periodoService = periodoService;
        this.permisoService = permisoService;
        this.monedaService = monedaService;
        this.clock = clock;
        this.cierreAnualService = cierreAnualService;
    }

    /** Constructor de compatibilidad para pruebas unitarias previas a T-069. */
    public PeriodoContableViewController(
            PeriodoContableService periodoService,
            PermisoService permisoService,
            MonedaService monedaService,
            Clock clock) {
        this(periodoService, permisoService, monedaService, clock, null);
    }

    @GetMapping
    @PreAuthorize(PERMISO_VER)
    public String vistaPeriodos(
            @RequestParam(required = false) Integer anio,
            Authentication authentication,
            Model model) {
        int anioActual = LocalDate.now(clock).getYear();
        int anioSeleccionado = anio != null ? anio : anioActual;

        List<Integer> anios = new ArrayList<>();
        for (int a = Math.max(2025, anioActual - 2); a <= anioActual + 1; a++) {
            anios.add(a);
        }
        if (!anios.contains(anioSeleccionado)) {
            anios.add(anioSeleccionado);
        }

        String usuario = authentication.getName();
        model.addAttribute("title", "Períodos y cierre");
        model.addAttribute("currentPage", "contabilidad");
        model.addAttribute("anioSeleccionado", anioSeleccionado);
        model.addAttribute("aniosDisponibles", anios);
        model.addAttribute("periodos", periodoService.listarAnio(anioSeleccionado));
        if (cierreAnualService != null) {
            model.addAttribute("cierreAnual", cierreAnualService.obtenerResumen(anioSeleccionado));
        }
        model.addAttribute("historialGeneral", periodoService.obtenerHistorialGeneral());
        model.addAttribute("puedeCerrar",
            permisoService.tienePermisoPorCodigo(usuario, "CONTABILIDAD_PERIODO_CERRAR"));
        model.addAttribute("puedeReabrir",
            permisoService.tienePermisoPorCodigo(usuario, "CONTABILIDAD_PERIODO_REABRIR"));
        model.addAttribute("puedeVerReportes",
            permisoService.tienePermisoPorCodigo(usuario, "CONTABILIDAD_REPORTES"));
        model.addAttribute("simboloMoneda", MonedaService.SIMBOLO_FUNCIONAL);

        return "modules/contabilidad/periodos";
    }
}
