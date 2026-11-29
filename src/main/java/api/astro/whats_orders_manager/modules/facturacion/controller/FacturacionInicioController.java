package api.astro.whats_orders_manager.modules.facturacion.controller;

import api.astro.whats_orders_manager.modules.facturacion.service.PanelFacturacionService;
import api.astro.whats_orders_manager.modules.regimen.panel.RegimenPanelService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * T-043 (ADR-048): página de inicio del módulo de Facturación (patrón de RrhhDashboardController). Solo lo que
 * requiere acción, el estado de Hacienda y los accesos; sin montos de ventas ni gráficos.
 */
@Controller
@RequestMapping("/facturas")
@RequiredArgsConstructor
public class FacturacionInicioController {

    /**
     * Parámetros propios del listado de facturas ({@code /facturas/lista}). Si llegan en {@code GET /facturas}
     * (enlaces o marcadores previos a T-061), se redirige con 302 a {@code /facturas/lista} preservando la consulta.
     */
    private static final Set<String> PARAMETROS_LISTADO = Set.of(
            "page", "size", "sortBy", "sortDir",
            "startDate", "endDate", "status", "isPaid",
            "estadoFE", "sustitutaPendiente", "desdeCierre", "hastaCierre", "clienteId"
    );

    private final PanelFacturacionService panelService;
    /** T-056: aviso de verificación del régimen y tope de compras del RTS. */
    private final RegimenPanelService regimenPanelService;
    /** T-057: aviso de cierre del régimen general (20-12 al 31-12 con un tramo SIMPLIFICADO siguiente). */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private api.astro.whats_orders_manager.modules.regimen.panel.AvisoCierreService avisoCierreService;

    @GetMapping({"", "/"})
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'FACTURA_VER')")
    public String inicio(
            @RequestParam MultiValueMap<String, String> params,
            Model model,
            Authentication authentication) {
        if (params != null && params.keySet().stream().anyMatch(PARAMETROS_LISTADO::contains)) {
            return "redirect:" + construirUrlListado(params);
        }
        PanelFacturacionService.Panel panel = panelService.obtener();
        model.addAttribute("contadores", panel.contadores());
        model.addAttribute("hacienda", panel.hacienda());
        // T-043 (review 1): ambiente de los contadores (null = sin ambiente activo) y la leyenda fija en ese caso
        String ambiente = panel.ambienteContadores() != null ? panel.ambienteContadores().name() : null;
        model.addAttribute("ambienteContadores", ambiente);
        // parámetro que los enlaces de comprobantes y notas añaden para listar solo ese ambiente (vacío = sin filtro)
        model.addAttribute("sufijoAmbiente", ambiente != null ? "&ambiente=" + ambiente : "");
        model.addAttribute("leyendaSinAmbiente", PanelFacturacionService.LEYENDA_SIN_AMBIENTE);
        model.addAttribute("regimenPanel", regimenPanelService.obtener());
        model.addAttribute("avisoCierre", avisoCierreService != null ? avisoCierreService.obtener().orElse(null) : null);
        return "modules/facturacion/inicio";
    }

    private static String construirUrlListado(MultiValueMap<String, String> params) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/facturas/lista");
        for (Map.Entry<String, List<String>> entry : params.entrySet()) {
            String nombre = UriUtils.encodeQueryParam(entry.getKey(), StandardCharsets.UTF_8);
            List<String> valores = entry.getValue();
            if (valores == null || valores.isEmpty()) {
                builder.queryParam(nombre);
                continue;
            }
            for (String valor : valores) {
                if (valor == null) {
                    builder.queryParam(nombre);
                } else {
                    builder.queryParam(nombre, UriUtils.encodeQueryParam(valor, StandardCharsets.UTF_8));
                }
            }
        }
        return builder.build(true).toUriString();
    }

    /** Compatibilidad con enlaces y marcadores previos al intercambio de rutas (T-061). */
    @GetMapping("/inicio")
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'FACTURA_VER')")
    public String redirigirInicio(Authentication authentication) {
        return "redirect:/facturas";
    }
}
