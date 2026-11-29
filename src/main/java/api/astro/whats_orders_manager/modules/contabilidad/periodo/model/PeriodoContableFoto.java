package api.astro.whats_orders_manager.modules.contabilidad.periodo.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Foto de totales al cerrar un período contable (ADR-079 §1c):
 * una fila por cuenta con movimientos en el mes y una fila resumen del balance de comprobación
 * ({@code esTotalGeneral = true}).
 */
@Entity
@Table(name = "periodos_contables_foto", indexes = {
    @Index(name = "idx_pcf_periodo", columnList = "periodo_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PeriodoContableFoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "periodo_id", nullable = false)
    private PeriodoContable periodo;

    @Column(name = "cuenta_id")
    private Long cuentaId;

    @Column(name = "cuenta_codigo", length = 50)
    private String cuentaCodigo;

    @Column(name = "cuenta_nombre", length = 200)
    private String cuentaNombre;

    @Column(name = "es_total_general", nullable = false)
    private boolean esTotalGeneral;

    @Column(name = "total_debe", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalDebe;

    @Column(name = "total_haber", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalHaber;

    @Column(name = "saldo", nullable = false, precision = 15, scale = 2)
    private BigDecimal saldo;

    @Column(name = "saldo_deudor", nullable = false, precision = 15, scale = 2)
    private BigDecimal saldoDeudor;

    @Column(name = "saldo_acreedor", nullable = false, precision = 15, scale = 2)
    private BigDecimal saldoAcreedor;

    @Column(name = "fecha_foto", nullable = false)
    private LocalDateTime fechaFoto;
}
