package api.astro.whats_orders_manager.modules.configuracion.controller;

import api.astro.whats_orders_manager.modules.facturacion.model.ConfiguracionFacturacion;
import api.astro.whats_orders_manager.modules.configuracion.dto.ProvinciaDTO;
import api.astro.whats_orders_manager.modules.configuracion.model.ConfiguracionNotificaciones;
import api.astro.whats_orders_manager.modules.configuracion.model.Empresa;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import api.astro.whats_orders_manager.modules.facturacion.scheduler.RecordatorioPagoScheduler;
import api.astro.whats_orders_manager.modules.facturacion.service.ConfiguracionFacturacionService;
import api.astro.whats_orders_manager.modules.configuracion.service.ConfiguracionNotificacionesService;
import api.astro.whats_orders_manager.shared.service.EmailService;
import api.astro.whats_orders_manager.modules.configuracion.service.EmpresaService;
import api.astro.whats_orders_manager.modules.configuracion.service.UbicacionService;
import api.astro.whats_orders_manager.modules.seguridad.service.PermisoService;
import api.astro.whats_orders_manager.modules.seguridad.service.UsuarioService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Controlador para la gestión de Configuración del Sistema
 * Maneja toda la configuración de la empresa, facturación, notificaciones, etc.
 * Solo accesible por usuarios con permisos de configuración.
 * 
 * @author Astro Dev Team
 * @version 3.0 - Sprint 4 - Con permisos granulares
 * @since Sprint 2
 */
@Controller
@RequestMapping("/configuracion")
@Slf4j
public class ConfiguracionController {

    static final String TAB_EMPRESA = "empresa";
    static final String TAB_PRESENTACIONES = "presentaciones";
    static final String TAB_REGIMEN_TRIBUTARIO = "regimen-tributario";
    static final String TAB_TOPE_COMPRAS_RTS = "tope-compras-rts";
    static final String TAB_PARAMETROS_RTS = "parametros-rts";
    static final Set<String> TABS_VALIDOS = Set.of(
            TAB_EMPRESA,
            "facturacion",
            "email",
            "parametros",
            "notificaciones",
            TAB_PRESENTACIONES,
            TAB_REGIMEN_TRIBUTARIO,
            TAB_TOPE_COMPRAS_RTS,
            TAB_PARAMETROS_RTS
    );

    private final EmpresaService empresaService;
    private final ConfiguracionFacturacionService configuracionFacturacionService;
    private final ConfiguracionNotificacionesService configuracionNotificacionesService;
    private final EmailService emailService;
    private final UbicacionService ubicacionService;
    private final UsuarioService usuarioService;
    private final PermisoService permisoService;
    private final Clock clock;
    private final RecordatorioPagoScheduler recordatorioPagoScheduler;

    @Autowired
    public ConfiguracionController(
            EmpresaService empresaService,
            ConfiguracionFacturacionService configuracionFacturacionService,
            ConfiguracionNotificacionesService configuracionNotificacionesService,
            EmailService emailService,
            UbicacionService ubicacionService,
            UsuarioService usuarioService,
            PermisoService permisoService,
            Clock clock,
            Optional<RecordatorioPagoScheduler> recordatorioPagoScheduler) {
        this.empresaService = empresaService;
        this.configuracionFacturacionService = configuracionFacturacionService;
        this.configuracionNotificacionesService = configuracionNotificacionesService;
        this.emailService = emailService;
        this.ubicacionService = ubicacionService;
        this.usuarioService = usuarioService;
        this.permisoService = permisoService;
        this.clock = clock;
        this.recordatorioPagoScheduler = recordatorioPagoScheduler.orElse(null);
    }

    /**
     * Página principal de configuración.
     * Unifica todos los tabs en /configuracion con soporte para ?tab=&lt;slug&gt;.
     *
     * GET /configuracion
     */
    @GetMapping
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONFIG_VER') "
            + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'REGIMEN_TRIBUTARIO_GESTIONAR') "
            + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'REGIMEN_TOPE_COMPRAS_GESTIONAR') "
            + "or @permisoService.tienePermisoPorCodigo(#authentication.name, 'REGIMEN_PARAMETROS_RTS_GESTIONAR')")
    public String index(@RequestParam(required = false) String tab, Model model, Authentication authentication) {
        String tabSolicitado = tab;
        if ((tabSolicitado == null || tabSolicitado.isBlank()) && model.asMap().get("activeTab") instanceof String flashTab) {
            tabSolicitado = flashTab;
        }
        String activeTab = resolverTabActivo(tabSolicitado, authentication);
        log.info("Accediendo a página de configuración - Tab: {}", activeTab);
        poblarModeloConfiguracion(model, activeTab);
        return "modules/configuracion/index";
    }

    private void poblarModeloConfiguracion(Model model, String activeTab) {
        Empresa empresa = empresaService.getEmpresaPrincipal();
        model.addAttribute("empresa", empresa);

        ConfiguracionFacturacion configuracion = configuracionFacturacionService.getOrCreateConfiguracion();
        model.addAttribute("configuracion", configuracion);

        String previewNumero = configuracion.formatearNumeroFactura(configuracion.getNumeroActual());
        model.addAttribute("previewNumero", previewNumero);

        ConfiguracionNotificaciones configuracionNotif = configuracionNotificacionesService.getOrCreateConfiguracion();
        model.addAttribute("configuracionNotif", configuracionNotif);

        List<ProvinciaDTO> provincias = ubicacionService.obtenerProvincias();
        model.addAttribute("provincias", provincias);

        LocalDate hoy = LocalDate.now(clock);
        model.addAttribute("hoy", hoy.toString());
        model.addAttribute("anio", hoy.getYear());
        model.addAttribute("activeTab", activeTab);
    }

    private String resolverTabActivo(String tab, Authentication authentication) {
        if (tab == null || tab.isBlank()) {
            return TAB_EMPRESA;
        }
        String candidato = tab.trim();
        if (!TABS_VALIDOS.contains(candidato)) {
            return TAB_EMPRESA;
        }
        if (!puedeAccederATab(candidato, authentication)) {
            return TAB_EMPRESA;
        }
        return candidato;
    }

    private boolean puedeAccederATab(String tab, Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        String email = authentication.getName();
        return switch (tab) {
            case TAB_PRESENTACIONES -> authentication.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
            case TAB_REGIMEN_TRIBUTARIO -> permisoService.tienePermisoPorCodigo(email, "REGIMEN_TRIBUTARIO_GESTIONAR")
                    || permisoService.tienePermisoPorCodigo(email, "CONFIG_VER");
            case TAB_TOPE_COMPRAS_RTS -> permisoService.tienePermisoPorCodigo(email, "REGIMEN_TOPE_COMPRAS_GESTIONAR");
            case TAB_PARAMETROS_RTS -> permisoService.tienePermisoPorCodigo(email, "REGIMEN_PARAMETROS_RTS_GESTIONAR")
                    || permisoService.tienePermisoPorCodigo(email, "REPORTE_D105_VER");
            default -> true;
        };
    }

    /**
     * Subruta compatible de configuración de empresa.
     *
     * GET /configuracion/empresa
     */
    @GetMapping("/empresa")
    public String empresaTab() {
        log.info("Redirigiendo /configuracion/empresa al tab empresa");
        return "redirect:/configuracion?tab=empresa";
    }

    /**
     * Guardar o actualizar datos de la empresa
     * 
     * POST /configuracion/empresa/guardar
     */
    @PostMapping("/empresa/guardar")
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONFIG_EDITAR_EMPRESA')")
    public String guardarEmpresa(
            @Valid @ModelAttribute("empresa") Empresa empresa,
            BindingResult result,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {

        log.info("Guardando datos de empresa: {}", empresa.getNombreEmpresa());

        if (result.hasErrors()) {
            log.error("Errores de validación al guardar empresa");
            redirectAttributes.addFlashAttribute("error", "Por favor corrige los errores en el formulario");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
            return "redirect:/configuracion";
        }

        try {
            Integer usuarioId = usuarioService.findByEmail(authentication.getName())
                    .map(Usuario::getIdUsuario)
                    .orElse(null);
            
            Empresa empresaGuardada = empresaService.saveOrUpdate(empresa, usuarioId);
            log.info("Empresa guardada exitosamente: ID {}", empresaGuardada.getIdEmpresa());
            redirectAttributes.addFlashAttribute("success", "Datos de la empresa guardados exitosamente");
            
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
            
        } catch (IllegalArgumentException e) {
            log.error("Error al guardar empresa: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        } catch (Exception e) {
            log.error("Error inesperado al guardar empresa", e);
            redirectAttributes.addFlashAttribute("error", "Error al guardar los datos de la empresa");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        }
        
        return "redirect:/configuracion";
    }

    /**
     * Subir logo de la empresa
     * 
     * POST /configuracion/empresa/subir-logo
     */
    @PostMapping("/empresa/subir-logo")
    public String subirLogo(
            @RequestParam("logo") MultipartFile file,
            @RequestParam("empresaId") Integer empresaId,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {

        log.info("Subiendo logo para empresa ID: {}", empresaId);

        if (file.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "Por favor selecciona un archivo");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
            return "redirect:/configuracion";
        }

        try {
            Integer usuarioId = usuarioService.findByEmail(authentication.getName())
                    .map(Usuario::getIdUsuario)
                    .orElse(null);
            
            empresaService.guardarLogo(empresaId, file, usuarioId);
            
            log.info("Logo subido exitosamente para empresa ID: {}", empresaId);
            redirectAttributes.addFlashAttribute("success", "Logo actualizado exitosamente");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
            
        } catch (IllegalArgumentException e) {
            log.error("Error de validación al subir logo: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        } catch (IOException e) {
            log.error("Error de I/O al subir logo", e);
            redirectAttributes.addFlashAttribute("error", "Error al guardar el archivo del logo");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        } catch (Exception e) {
            log.error("Error inesperado al subir logo", e);
            redirectAttributes.addFlashAttribute("error", "Error inesperado al subir el logo");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        }
        
        return "redirect:/configuracion";
    }

    /**
     * Subir favicon de la empresa
     * 
     * POST /configuracion/empresa/subir-favicon
     */
    @PostMapping("/empresa/subir-favicon")
    public String subirFavicon(
            @RequestParam("favicon") MultipartFile file,
            @RequestParam("empresaId") Integer empresaId,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {

        log.info("Subiendo favicon para empresa ID: {}", empresaId);

        if (file.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "Por favor selecciona un archivo");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
            return "redirect:/configuracion";
        }

        try {
            Integer usuarioId = usuarioService.findByEmail(authentication.getName())
                    .map(Usuario::getIdUsuario)
                    .orElse(null);
            
            empresaService.guardarFavicon(empresaId, file, usuarioId);
            
            log.info("Favicon subido exitosamente para empresa ID: {}", empresaId);
            redirectAttributes.addFlashAttribute("success", "Favicon actualizado exitosamente");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
            
        } catch (IllegalArgumentException e) {
            log.error("Error de validación al subir favicon: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        } catch (IOException e) {
            log.error("Error de I/O al subir favicon", e);
            redirectAttributes.addFlashAttribute("error", "Error al guardar el archivo del favicon");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        } catch (Exception e) {
            log.error("Error inesperado al subir favicon", e);
            redirectAttributes.addFlashAttribute("error", "Error inesperado al subir el favicon");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        }
        
        return "redirect:/configuracion";
    }

    /**
     * Eliminar logo de la empresa
     * 
     * POST /configuracion/empresa/eliminar-logo
     */
    @PostMapping("/empresa/eliminar-logo")
    public String eliminarLogo(
            @RequestParam("empresaId") Integer empresaId,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {

        log.info("Eliminando logo de empresa ID: {}", empresaId);

        try {
            Integer usuarioId = usuarioService.findByEmail(authentication.getName())
                    .map(Usuario::getIdUsuario)
                    .orElse(null);
            
            empresaService.eliminarLogo(empresaId, usuarioId);
            
            log.info("Logo eliminado exitosamente para empresa ID: {}", empresaId);
            redirectAttributes.addFlashAttribute("success", "Logo eliminado exitosamente");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
            
        } catch (Exception e) {
            log.error("Error al eliminar logo", e);
            redirectAttributes.addFlashAttribute("error", "Error al eliminar el logo");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        }
        
        return "redirect:/configuracion";
    }

    /**
     * Eliminar favicon de la empresa
     * 
     * POST /configuracion/empresa/eliminar-favicon
     */
    @PostMapping("/empresa/eliminar-favicon")
    public String eliminarFavicon(
            @RequestParam("empresaId") Integer empresaId,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {

        log.info("Eliminando favicon de empresa ID: {}", empresaId);

        try {
            Integer usuarioId = usuarioService.findByEmail(authentication.getName())
                    .map(Usuario::getIdUsuario)
                    .orElse(null);
            
            empresaService.eliminarFavicon(empresaId, usuarioId);
            
            log.info("Favicon eliminado exitosamente para empresa ID: {}", empresaId);
            redirectAttributes.addFlashAttribute("success", "Favicon eliminado exitosamente");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
            
        } catch (Exception e) {
            log.error("Error al eliminar favicon", e);
            redirectAttributes.addFlashAttribute("error", "Error al eliminar el favicon");
            redirectAttributes.addFlashAttribute("activeTab", "empresa");
        }
        
        return "redirect:/configuracion";
    }

    // ==================== FACTURACIÓN ====================

    /**
     * Subruta compatible de configuración de facturación.
     *
     * GET /configuracion/facturacion
     */
    @GetMapping("/facturacion")
    public String facturacionTab() {
        log.info("Redirigiendo /configuracion/facturacion al tab facturacion");
        return "redirect:/configuracion?tab=facturacion";
    }

    /**
     * Guardar o actualizar configuración de facturación
     * 
     * POST /configuracion/facturacion/guardar
     */
    @PostMapping("/facturacion/guardar")
    public String guardarConfiguracionFacturacion(
            @Valid @ModelAttribute("configuracion") ConfiguracionFacturacion configuracion,
            BindingResult result,
            RedirectAttributes redirectAttributes) {
        
        log.info("Guardando configuración de facturación: Serie={}", configuracion.getSerieFactura());
        
        if (result.hasErrors()) {
            log.error("Errores de validación al guardar configuración de facturación");
            redirectAttributes.addFlashAttribute("error", "Por favor corrige los errores en el formulario");
            redirectAttributes.addFlashAttribute("activeTab", "facturacion");
            return "redirect:/configuracion?tab=facturacion";
        }
        
        try {
            // Validar configuración
            configuracionFacturacionService.validarConfiguracion(configuracion);
            
            ConfiguracionFacturacion configuracionGuardada = configuracionFacturacionService.saveOrUpdate(configuracion);
            log.info("Configuración de facturación guardada exitosamente: ID {}", configuracionGuardada.getId());
            redirectAttributes.addFlashAttribute("success", "Configuración de facturación guardada exitosamente");
            
            redirectAttributes.addFlashAttribute("activeTab", "facturacion");
            
        } catch (IllegalArgumentException | IllegalStateException e) {
            log.error("Error al guardar configuración de facturación: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            redirectAttributes.addFlashAttribute("activeTab", "facturacion");
        } catch (Exception e) {
            log.error("Error inesperado al guardar configuración de facturación", e);
            redirectAttributes.addFlashAttribute("error", "Error al guardar la configuración de facturación");
            redirectAttributes.addFlashAttribute("activeTab", "facturacion");
        }
        
        return "redirect:/configuracion?tab=facturacion";
    }

    /**
     * Ejecuta manualmente el scheduler de recordatorios de pago
     * Útil para testing sin esperar a las 9:00 AM
     * 
     * POST /configuracion/ejecutar-recordatorios
     */
    @PostMapping("/ejecutar-recordatorios")
    @ResponseBody
    public String ejecutarRecordatorios() {
        try {
            if (recordatorioPagoScheduler == null) {
                log.warn("⚠️ Scheduler de recordatorios no disponible en este arranque");
                return "ERROR: Scheduler no disponible";
            }
            log.info("🔧 Ejecutando scheduler de recordatorios manualmente desde admin");
            recordatorioPagoScheduler.ejecutarManualmente();
            return "OK";
        } catch (Exception e) {
            log.error("❌ Error al ejecutar recordatorios manualmente: {}", e.getMessage());
            return "ERROR: " + e.getMessage();
        }
    }

    // ==================== NOTIFICACIONES ====================

    /**
     * Subruta compatible de configuración de notificaciones.
     *
     * GET /configuracion/notificaciones
     */
    @GetMapping("/notificaciones")
    public String notificaciones() {
        log.info("Redirigiendo /configuracion/notificaciones al tab notificaciones");
        return "redirect:/configuracion?tab=notificaciones";
    }

    /**
     * Guarda la configuración de notificaciones
     * 
     * POST /configuracion/notificaciones/guardar
     */
    @PostMapping("/notificaciones/guardar")
    public String guardarNotificaciones(
            @Valid @ModelAttribute("configuracionNotif") ConfiguracionNotificaciones configuracion,
            BindingResult result,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {

        log.info("Guardando configuración de notificaciones");

        try {
            // Validar errores
            if (result.hasErrors()) {
                log.warn("Errores de validación en configuración de notificaciones");
                redirectAttributes.addFlashAttribute("error", "Por favor, corrija los errores en el formulario");
                redirectAttributes.addFlashAttribute("activeTab", "notificaciones");
                return "redirect:/configuracion?tab=notificaciones";
            }

            Integer usuarioId = usuarioService.findByEmail(authentication.getName())
                    .map(Usuario::getIdUsuario)
                    .orElse(null);

            ConfiguracionNotificaciones guardada = configuracionNotificacionesService.saveOrUpdate(configuracion, usuarioId);
            
            log.info("✅ Configuración de notificaciones guardada exitosamente: {}", guardada);
            redirectAttributes.addFlashAttribute("success", "Configuración de notificaciones guardada correctamente");
            redirectAttributes.addFlashAttribute("activeTab", "notificaciones");
            
        } catch (IllegalArgumentException | IllegalStateException e) {
            log.error("Error al guardar configuración de notificaciones: {}", e.getMessage());
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            redirectAttributes.addFlashAttribute("activeTab", "notificaciones");
        } catch (Exception e) {
            log.error("Error inesperado al guardar configuración de notificaciones", e);
            redirectAttributes.addFlashAttribute("error", "Error al guardar la configuración de notificaciones");
            redirectAttributes.addFlashAttribute("activeTab", "notificaciones");
        }
        
        return "redirect:/configuracion?tab=notificaciones";
    }

    /**
     * Envía un email de prueba al administrador
     * 
     * POST /configuracion/notificaciones/probar-email
     */
    @PostMapping("/notificaciones/probar-email")
    @ResponseBody
    public String probarEmail(@RequestParam String emailDestino) {
        try {
            log.info("📧 Enviando email de prueba a: {}", emailDestino);
            
            boolean enviado = emailService.enviarEmailPrueba(emailDestino);
            
            if (enviado) {
                return "OK";
            } else {
                return "ERROR: No se pudo enviar el email";
            }
            
        } catch (Exception e) {
            log.error("❌ Error al enviar email de prueba: {}", e.getMessage());
            return "ERROR: " + e.getMessage();
        }
    }

}
