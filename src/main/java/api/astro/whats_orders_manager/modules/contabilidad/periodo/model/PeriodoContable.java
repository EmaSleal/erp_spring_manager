package api.astro.whats_orders_manager.modules.contabilidad.periodo.model;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.YearMonth;

/**
 * Período contable mensual (ADR-079 §1a). Un mes sin fila en {@code periodos_contables}
 * se considera {@link EstadoPeriodoContable#ABIERTO}.
 */
@Entity
@Table(name = "periodos_contables", uniqueConstraints = {
    @UniqueConstraint(name = "uk_periodo_contable_anio_mes", columnNames = {"anio", "mes"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PeriodoContable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private int anio;

    @Column(nullable = false)
    private int mes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    @Builder.Default
    private EstadoPeriodoContable estado = EstadoPeriodoContable.ABIERTO;

    @Column(name = "cerrado_por")
    private Integer cerradoPor;

    @Column(name = "fecha_cierre")
    private LocalDateTime fechaCierre;

    @Column(name = "reabierto_por")
    private Integer reabiertoPor;

    @Column(name = "fecha_reapertura")
    private LocalDateTime fechaReapertura;

    @Column(name = "motivo_reapertura", length = 300)
    private String motivoReapertura;

    @Column(name = "total_debe_cierre", precision = 15, scale = 2)
    private BigDecimal totalDebeCierre;

    @Column(name = "total_haber_cierre", precision = 15, scale = 2)
    private BigDecimal totalHaberCierre;

    @Column(name = "cantidad_asientos_cierre")
    private Integer cantidadAsientosCierre;

    public YearMonth toYearMonth() {
        return YearMonth.of(anio, mes);
    }

    public boolean estaCerrado() {
        return estado == EstadoPeriodoContable.CERRADO;
    }
}
