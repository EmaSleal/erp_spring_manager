package api.astro.whats_orders_manager.modules.contabilidad.controller;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAceptacionComprobante;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.service.CuentaPorPagarService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.util.ConversionMoneda;
import api.astro.whats_orders_manager.modules.proveedores.service.ProveedorService;
import api.astro.whats_orders_manager.modules.seguridad.dto.ModuloDTO;
import api.astro.whats_orders_manager.shared.service.MonedaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Controlador de vistas para el módulo de Contabilidad.
 * 
 * @author Sistema ERP
 * @version 1.0
 * @since Sprint 5 - Fase 3
 */
@Controller
@RequestMapping("/contabilidad")
@RequiredArgsConstructor
@Slf4j
public class ContabilidadViewController {

    private final CuentaPorPagarService cuentaPorPagarService;
    private final ProveedorService proveedorService;
    private final MonedaService monedaService;
    private final Clock clock;


    /**
     * Muestra la página principal de Contabilidad.
     * GET /contabilidad
     */
    @GetMapping
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_VER')")
    public String mostrarContabilidad(Model model, Authentication authentication) {
        log.info("Accediendo a módulo de Contabilidad");

        try {
            model.addAttribute("title", "Contabilidad");
            model.addAttribute("currentPage", "contabilidad");
            
            // Cargar submódulos de contabilidad
            List<ModuloDTO> modulos = cargarSubmodulosContabilidad();
            model.addAttribute("modulos", modulos);
            
            return "modules/contabilidad/contabilidad";
            
        } catch (Exception e) {
            log.error("Error al cargar módulo de Contabilidad: {}", e.getMessage(), e);
            model.addAttribute("error", "Error al cargar el módulo de Contabilidad");
            return "error/error";
        }
    }
    
    /**
     * Displays the Cuentas por Pagar list view with summary statistics.
     * GET /contabilidad/cuentas-pagar
     */
    @GetMapping("/cuentas-pagar")
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'CUENTA_PAGAR_VER')")
    public String cuentasPagar(@RequestParam(required = false) EstadoAceptacionComprobante aceptacion, Model model,
                               Authentication authentication) {
        log.info("Accessing Cuentas por Pagar view");

        List<CuentaPorPagar> todas = cuentaPorPagarService.findAll();
        // T-054: filtro por estado de aceptación del comprobante (los totales de arriba son de todas las cuentas)
        List<CuentaPorPagar> cuentas = aceptacion == null ? todas
            : todas.stream().filter(c -> c.getEstadoAceptacion() == aceptacion).toList();
        LocalDate hoy = LocalDate.now(clock);
        // días desde la fecha del comprobante, solo de las pendientes no anuladas
        Map<Long, Long> diasPendientes = new HashMap<>();
        for (CuentaPorPagar c : cuentas) {
            if (c.getEstadoAceptacion() == EstadoAceptacionComprobante.PENDIENTE && c.getEstado() != EstadoCuentaPorPagar.ANULADA
                && c.getFechaComprobante() != null) {
                diasPendientes.put(c.getId(), ChronoUnit.DAYS.between(c.getFechaComprobante(), hoy));
            }
        }

        // ADR-011: totales en CRC; cada CxP se convierte con su propio tipo de cambio
        BigDecimal totalSaldoPendiente = todas.stream()
            .filter(c -> c.getEstado() != EstadoCuentaPorPagar.PAGADA && c.getEstado() != EstadoCuentaPorPagar.ANULADA)
            .map(c -> ConversionMoneda.montoEnCrcReporte(c.getSaldoPendiente(), c.getMoneda(), c.getTipoCambio()))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        long countVencidas = todas.stream()
            .filter(c -> c.getEstado() == EstadoCuentaPorPagar.VENCIDA)
            .count();

        BigDecimal totalPagado = todas.stream()
            .filter(c -> c.getEstado() == EstadoCuentaPorPagar.PAGADA)
            .map(c -> ConversionMoneda.montoEnCrcReporte(c.getMonto(), c.getMoneda(), c.getTipoCambio()))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        model.addAttribute("cuentas", cuentas);
        model.addAttribute("estados", EstadoCuentaPorPagar.values());
        model.addAttribute("aceptaciones", EstadoAceptacionComprobante.values());
        model.addAttribute("filtroAceptacion", aceptacion != null ? aceptacion.name() : "");
        model.addAttribute("diasPendientes", diasPendientes);
        model.addAttribute("totalSaldoPendiente", totalSaldoPendiente);
        model.addAttribute("countVencidas", countVencidas);
        model.addAttribute("totalPagado", totalPagado);
        // Alta de CxP manual (ADR-016): proveedores activos y monedas del modal
        model.addAttribute("proveedores", proveedorService.findActivos());
        model.addAttribute("monedas", MonedaFE.values());
        model.addAttribute("simboloMoneda", monedaService.obtenerSimboloMoneda());

        return "modules/contabilidad/cuentas-pagar";
    }

    /**
     * Carga los submódulos disponibles del módulo de Contabilidad
     */
    private List<ModuloDTO> cargarSubmodulosContabilidad() {
        List<ModuloDTO> modulos = new ArrayList<>();
        
        // Cuentas
        modulos.add(new ModuloDTO(
            "Cuentas",
            "Plan de cuentas contable",
            "fas fa-list-alt",
            "var(--contabilidad-cuentas)",
            "/contabilidad/cuentas",
            true, // Próximamente
            true   // Visible
        ));

        // Asientos Contables
        modulos.add(new ModuloDTO(
            "Asientos",
            "Registro de asientos contables",
            "fas fa-book-open",
            "var(--contabilidad-asientos)",
            "/contabilidad/asientos",
            true, // Próximamente
            true   // Visible
        ));

        // Cuentas por Cobrar
        modulos.add(new ModuloDTO(
            "Cuentas por Cobrar",
            "Gestión de cobros y saldos",
            "fas fa-hand-holding-usd",
            "var(--contabilidad-cuentas-cobrar)",
            "/contabilidad/cuentas-cobrar",
            false,
            true
        ));

        // Cuentas por Pagar
        modulos.add(new ModuloDTO(
            "Cuentas por Pagar",
            "Control de pagos a proveedores",
            "fas fa-file-invoice-dollar",
            "var(--contabilidad-cuentas-pagar)",
            "/contabilidad/cuentas-pagar",
            true,
            true
        ));

        // Reportes Contables
        modulos.add(new ModuloDTO(
            "Reportes",
            "Balance, estado de resultados",
            "fas fa-chart-line",
            "var(--contabilidad-reportes)",
            "/contabilidad/reportes",
            true,
            true
        ));

        // Balance General
        modulos.add(new ModuloDTO(
            "Balance General",
            "Estado financiero de activos",
            "fas fa-balance-scale",
            "var(--contabilidad-balance-general)",
            "/contabilidad/reportes/balance-general",
            true,
            true
        ));

        // Estado de Resultados
        modulos.add(new ModuloDTO(
            "Estado de Resultados",
            "Ingresos, costos y utilidad",
            "fas fa-chart-bar",
            "var(--contabilidad-estado-resultados)",
            "/contabilidad/reportes/estado-resultados",
            true,
            true
        ));

        // Flujo de Caja
        modulos.add(new ModuloDTO(
            "Flujo de Caja",
            "Movimientos de efectivo",
            "fas fa-money-bill-wave",
            "var(--contabilidad-flujo-caja)",
            "/contabilidad/flujo-caja",
            false,
            true
        ));

        // Parámetros Contables
        modulos.add(new ModuloDTO(
            "Parámetros",
            "Mapeo de claves a cuentas contables",
            "fas fa-sliders-h",
            "var(--contabilidad-parametros)",
            "/contabilidad/parametros",
            true,
            true
        ));

        // Períodos y cierre (ADR-079)
        modulos.add(new ModuloDTO(
            "Períodos y cierre",
            "Cierre mensual, foto de totales e historial",
            "fas fa-calendar-check",
            "var(--contabilidad-parametros)",
            "/contabilidad/periodos",
            true,
            true
        ));

        log.debug("Submódulos de contabilidad cargados: {}", modulos.size());
        return modulos;
    }
}
