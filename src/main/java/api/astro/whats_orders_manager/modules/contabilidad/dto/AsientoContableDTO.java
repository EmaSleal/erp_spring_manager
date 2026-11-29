package api.astro.whats_orders_manager.modules.contabilidad.dto;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * DTO para transferencia de datos de AsientoContable.
 * 
 * @author Sistema ERP
 * @version 1.0
 * @since Sprint 5 - Fase 2
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AsientoContableDTO {
    
    private Long idAsiento;
    private String numero;
    private LocalDate fecha;
    private LocalDate fechaOriginal;
    private String motivoCorrimiento;
    private String concepto;
    private TipoAsiento tipo;
    private EstadoAsiento estado;
    
    // Relaciones
    private Long facturaId;
    private String facturaNumero;
    
    /** Nota de crédito que originó el asiento de reversión (ADR-047 §3); null si no viene de una nota. */
    private Long notaFacturaId;
    private String notaFacturaNumero;

    private Long pagoId;
    private String pagoReferencia;
    
    // Reversión (ADR-023)
    private Long revertidoPorId;
    private String revertidoPorNumero;
    private Long reversionDeId;
    private String reversionDeNumero;
    
    // Detalles del asiento
    @Builder.Default
    private List<DetalleAsientoDTO> detalles = new ArrayList<>();
    
    // Campos de auditoría
    private Integer creadoPor;
    private Integer modificadoPor;
    private LocalDate fechaCreacion;
    private LocalDate fechaModificacion;
    
    // Totales calculados
    private BigDecimal totalDebe;
    private BigDecimal totalHaber;
    private BigDecimal diferencia;
    private Boolean estaCuadrado;
    
    // Información de estado
    private Boolean puedeModificarse;
    private Boolean puedeContabilizarse;
    private Boolean puedeRevertirse;
    private Boolean esAutomatico;
    private Boolean esEditable;
}
