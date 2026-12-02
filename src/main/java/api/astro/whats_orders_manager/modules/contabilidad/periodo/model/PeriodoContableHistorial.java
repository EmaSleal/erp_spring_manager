package api.astro.whats_orders_manager.modules.contabilidad.periodo.model;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.AccionPeriodoContable;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Bitácora inmutable de cierres y reaperturas de períodos contables (ADR-079 §1d).
 * Solo inserción desde la aplicación (sin UPDATE ni DELETE).
 */
@Entity
@Immutable
@Table(name = "periodos_contables_historial", indexes = {
    @Index(name = "idx_pch_periodo", columnList = "periodo_id")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class PeriodoContableHistorial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "periodo_id", nullable = false, updatable = false)
    private PeriodoContable periodo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private AccionPeriodoContable accion;

    @Column(name = "usuario_id", updatable = false)
    private Integer usuarioId;

    @Column(name = "usuario_nombre", nullable = false, length = 120, updatable = false)
    private String usuarioNombre;

    @Column(name = "fecha_hora", nullable = false, updatable = false)
    private LocalDateTime fechaHora;

    @Column(nullable = false, length = 300, updatable = false)
    private String motivo;

    @Column(name = "total_debe", precision = 15, scale = 2, updatable = false)
    private BigDecimal totalDebe;

    @Column(name = "total_haber", precision = 15, scale = 2, updatable = false)
    private BigDecimal totalHaber;

    @Column(name = "cantidad_asientos", updatable = false)
    private Integer cantidadAsientos;
}
