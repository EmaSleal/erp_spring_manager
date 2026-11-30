package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.model;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Registro de un cierre anual (ADR-080 §4c, ADR-083 §1). A lo sumo un registro {@code VIGENTE} por año;
 * las reversiones conservan el historial completo.
 */
@Entity
@Table(name = "cierres_anuales", indexes = {
    @Index(name = "idx_ca_anio", columnList = "anio")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CierreAnual {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer anio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private EstadoCierreAnual estado;

    @Column(name = "asiento_cierre_id")
    private Long asientoCierreId;

    @Column(name = "asiento_traslado_id")
    private Long asientoTrasladoId;

    @Column(name = "asiento_reversion_cierre_id")
    private Long asientoReversionCierreId;

    @Column(name = "asiento_reversion_traslado_id")
    private Long asientoReversionTrasladoId;

    @Column(name = "resultado_neto", nullable = false, precision = 15, scale = 2)
    private BigDecimal resultadoNeto;

    @Column(name = "cerrado_por")
    private Integer cerradoPor;

    @Column(name = "cerrado_por_nombre", nullable = false, length = 120)
    private String cerradoPorNombre;

    @Column(name = "fecha_cierre", nullable = false)
    private LocalDateTime fechaCierre;

    @Column(name = "revertido_por")
    private Integer revertidoPor;

    @Column(name = "revertido_por_nombre", length = 120)
    private String revertidoPorNombre;

    @Column(name = "fecha_reversion")
    private LocalDateTime fechaReversion;

    @Column(name = "motivo_reversion", length = 300)
    private String motivoReversion;

    public boolean estaVigente() {
        return estado == EstadoCierreAnual.VIGENTE;
    }
}
