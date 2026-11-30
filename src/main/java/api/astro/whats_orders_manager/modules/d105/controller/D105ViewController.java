package api.astro.whats_orders_manager.modules.d105.controller;

import api.astro.whats_orders_manager.modules.d105.service.D105CalculoService;
import api.astro.whats_orders_manager.modules.d105.service.D105Conciliacion;
import api.astro.whats_orders_manager.modules.d105.service.D105ConciliacionService;
import api.astro.whats_orders_manager.modules.d105.service.D105ExportService;
import api.astro.whats_orders_manager.modules.d105.service.D105Periodo;
import api.astro.whats_orders_manager.modules.d105.service.D105Resultado;
import api.astro.whats_orders_manager.modules.d105.service.ParametrosRtsNoDefinidosException;
import api.astro.whats_orders_manager.shared.util.ResponseUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;

/**
 * Pantalla del D-105 (T-070): vista trimestral o mensual del mismo cálculo, conciliación al pie y exportación a Excel,
 * CSV y PDF. Solo lectura. Sin parámetros del D-105 para el período, muestra el aviso y ninguna cifra.
 */
@Controller
@RequestMapping("/contabilidad/d105")
@RequiredArgsConstructor
@Slf4j
public class D105ViewController {

    static final String PERMISO = "@permisoService.tienePermisoPorCodigo(#authentication.name, 'REPORTE_D105_VER')";

    private final D105CalculoService calculo;
    private final D105ConciliacionService conciliacion;
    private final D105ExportService exportacion;
    private final Clock clock;

    @GetMapping
    @PreAuthorize(PERMISO)
    public String ver(@RequestParam(required = false) String modo, @RequestParam(required = false) Integer anio,
                      @RequestParam(required = false) Integer trimestre, @RequestParam(required = false) Integer mes,
                      Model model, Authentication authentication) {
        LocalDate hoy = LocalDate.now(clock);
        model.addAttribute("title", "D-105 · Registro de compras");
        model.addAttribute("currentPage", "contabilidad");
        model.addAttribute("hoy", hoy);
        D105Periodo periodo;
        try {
            periodo = D105Periodo.resolver(modo, anio, trimestre, mes, hoy);
        } catch (IllegalArgumentException e) {
            model.addAttribute("errorPeriodo", e.getMessage());
            periodo = D105Periodo.resolver(null, null, null, null, hoy);
        }
        model.addAttribute("periodo", periodo);
        try {
            D105Resultado resultado = calculo.calcular(periodo.desde(), periodo.hasta());
            D105Conciliacion conc = conciliacion.conciliar(resultado);
            model.addAttribute("resultado", resultado);
            model.addAttribute("conciliacion", conc);
            model.addAttribute("montoComparado", D105Conciliacion.MONTO_COMPARADO);
            model.addAttribute("notaFechas", D105Conciliacion.NOTA_FECHAS);
        } catch (ParametrosRtsNoDefinidosException e) {
            model.addAttribute("parametrosFaltantes", true);
            model.addAttribute("mensajeParametros", e.getMessage());
        }
        return "modules/contabilidad/d105";
    }

    @GetMapping("/exportar/{formato}")
    @PreAuthorize(PERMISO)
    public ResponseEntity<byte[]> exportar(@PathVariable String formato, @RequestParam(required = false) String modo,
                                      @RequestParam(required = false) Integer anio,
                                      @RequestParam(required = false) Integer trimestre,
                                      @RequestParam(required = false) Integer mes, Authentication authentication) {
        D105Resultado resultado;
        D105Periodo periodo;
        try {
            periodo = D105Periodo.resolver(modo, anio, trimestre, mes, LocalDate.now(clock));
            resultado = calculo.calcular(periodo.desde(), periodo.hasta());
        } catch (ParametrosRtsNoDefinidosException e) {
            return texto(HttpStatus.CONFLICT, e.getMessage());
        } catch (IllegalArgumentException e) {
            return texto(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        String base = "d105-" + periodo.etiqueta();
        try {
            return switch (formato.toLowerCase()) {
                case "excel" -> ResponseUtil.excel(exportacion.excel(resultado), base + ".xlsx");
                case "csv" -> ResponseUtil.csv(exportacion.csv(resultado), base + ".csv");
                case "pdf" -> ResponseUtil.pdf(exportacion.pdf(resultado), base + ".pdf");
                default -> texto(HttpStatus.NOT_FOUND, "Formato de exportación desconocido");
            };
        } catch (RuntimeException e) {
            log.error("Error al exportar el D-105 ({}): {}", formato, e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    private static ResponseEntity<byte[]> texto(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).header("Content-Type", "text/plain;charset=UTF-8")
            .body(mensaje.getBytes(StandardCharsets.UTF_8));
    }
}
