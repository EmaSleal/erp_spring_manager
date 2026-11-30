package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Descarga del paquete contable de un rango (T-068, ADR-082 §2): un .xlsx con todas las hojas y un CSV por reporte.
 * Mismo permiso que el resto de los reportes contables.
 */
@Controller
@RequestMapping("/contabilidad/reportes/paquete")
@RequiredArgsConstructor
@Slf4j
public class PaqueteContableController {

    public static final String TIPO_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final PaqueteContableService paqueteService;
    private final Clock clock;
    @Value("${app.version:desconocida}")
    private String version;

    @GetMapping
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_REPORTES')")
    public ResponseEntity<byte[]> paquete(Authentication authentication,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin) {
        PaqueteContableDatos datos = armar(fechaInicio, fechaFin);
        byte[] xlsx = PaqueteContableXlsx.generar(datos, LocalDateTime.now(clock), authentication.getName(), version);
        log.info("Paquete contable {} a {} generado por {}", fechaInicio, fechaFin, authentication.getName());
        return descarga(xlsx, MediaType.parseMediaType(TIPO_XLSX), "paquete-contable-" + fechaInicio + "_" + fechaFin + ".xlsx");
    }

    @GetMapping("/csv")
    @PreAuthorize("@permisoService.tienePermisoPorCodigo(#authentication.name, 'CONTABILIDAD_REPORTES')")
    public ResponseEntity<byte[]> csv(Authentication authentication, @RequestParam String reporte,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaInicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fechaFin) {
        if (!PaqueteContableCsv.REPORTES.contains(reporte)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Reporte desconocido; use uno de " + PaqueteContableCsv.REPORTES);
        }
        byte[] csv = PaqueteContableCsv.generar(reporte, armar(fechaInicio, fechaFin));
        if (csv == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Ningún mes del rango está en régimen general");
        }
        return descarga(csv, new MediaType("text", "csv", StandardCharsets.UTF_8), reporte + "-" + fechaInicio + "_" + fechaFin + ".csv");
    }

    private PaqueteContableDatos armar(LocalDate fechaInicio, LocalDate fechaFin) {
        if (fechaInicio.isAfter(fechaFin)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha de inicio no puede ser posterior a la fecha de fin");
        }
        return paqueteService.armar(fechaInicio, fechaFin);
    }

    private static ResponseEntity<byte[]> descarga(byte[] contenido, MediaType tipo, String archivo) {
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(archivo).build().toString())
            .contentType(tipo)
            .body(contenido);
    }
}
