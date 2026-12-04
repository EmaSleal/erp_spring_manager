package api.astro.whats_orders_manager.modules.facturacion.service;

import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Servicio para generar números consecutivos de pagos.
 * Formato: PAG-YYYYMMDD-NNNN
 *
 * <p>T-066 (ADR-081): el consecutivo del día sale de {@link NumeracionDocumentos}, con la fila de la secuencia
 * bloqueada en la transacción del pago; ya no se calcula máximo + 1.
 * 
 * @author Sistema ERP
 * @version 1.0
 * @since Sprint 5 - Fase 1
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NumeroPagoGeneratorService {
    
    private final NumeracionDocumentos numeracion;
    private final Clock clock;
    
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("yyyyMMdd");
    
    /**
     * Genera el siguiente número de pago disponible para la fecha actual según el {@link Clock} inyectado (ADR-060).
     * Formato: PAG-YYYYMMDD-NNNN
     * 
     * @return Número de pago único
     */
    public String generarNumeroPago() {
        return generarNumeroPago(LocalDate.now(clock));
    }
    
    /**
     * Genera el siguiente número de pago disponible para una fecha específica.
     * Formato: PAG-YYYYMMDD-NNNN
     * 
     * @param fecha Fecha para la cual generar el número (si es null se usa la fecha actual del {@link Clock})
     * @return Número de pago único
     */
    public String generarNumeroPago(LocalDate fecha) {
        LocalDate fechaEfectiva = fecha != null ? fecha : LocalDate.now(clock);
        String numeroPago = numeracion.pagoCliente(fechaEfectiva);
        log.debug("Número de pago generado: {}", numeroPago);
        return numeroPago;
    }
    
    /**
     * Valida que un número de pago cumpla con el formato esperado.
     * 
     * @param numeroPago Número a validar
     * @return true si el formato es válido
     */
    public boolean validarFormato(String numeroPago) {
        if (numeroPago == null || numeroPago.isEmpty()) {
            return false;
        }
        
        // Patrón: PAG-YYYYMMDD-NNNN
        String patron = "^PAG-\\d{8}-\\d{4}$";
        return numeroPago.matches(patron);
    }
    
    /**
     * Extrae la fecha de un número de pago.
     * 
     * @param numeroPago Número de pago
     * @return Fecha extraída o null si el formato es inválido
     */
    public LocalDate extraerFecha(String numeroPago) {
        if (!validarFormato(numeroPago)) {
            return null;
        }
        
        try {
            String[] partes = numeroPago.split("-");
            String fechaStr = partes[1];
            return LocalDate.parse(fechaStr, FORMATO_FECHA);
        } catch (Exception e) {
            log.error("Error al extraer fecha del número de pago: {}", numeroPago, e);
            return null;
        }
    }
    
    /**
     * Extrae el consecutivo de un número de pago.
     * 
     * @param numeroPago Número de pago
     * @return Consecutivo o 0 si el formato es inválido
     */
    public int extraerConsecutivo(String numeroPago) {
        if (!validarFormato(numeroPago)) {
            return 0;
        }
        
        try {
            String[] partes = numeroPago.split("-");
            return Integer.parseInt(partes[2]);
        } catch (Exception e) {
            log.error("Error al extraer consecutivo del número de pago: {}", numeroPago, e);
            return 0;
        }
    }
}
