package api.astro.whats_orders_manager.modules.d105.model;

import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Declaración D-105 de un trimestre del régimen simplificado (T-072, ADR-087, docs/diseno/DECLARACION_D105.md): congela lo
 * que se declaró (totales, categorías y líneas) y guarda el ciclo CALCULADA → PRESENTADA → PAGADA con sus asientos.
 *
 * Una sola ORIGINAL no ANULADA por año y trimestre: lo garantiza el índice único sobre la columna generada
 * {@code original_activa_clave} de MySQL (V71; no se mapea aquí) y, antes de él, el servicio.
 * Una RECTIFICATIVA guarda además la diferencia de cada impuesto frente a la declaración anterior de la cadena
 * ({@code diferenciaIva}, {@code diferenciaRenta}, con signo); sus totales son el cálculo completo de ese día.
 */
@Entity
@Table(name = "declaracion_rts", indexes = {
    @Index(name = "idx_declaracion_rts_periodo", columnList = "anio, trimestre")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeclaracionRts {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private int anio;

    @Column(nullable = false)
    private int trimestre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private TipoDeclaracionRts tipo;

    /** Para una rectificativa, la ORIGINAL de la cadena. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "declaracion_original_id")
    @ToString.Exclude
    private DeclaracionRts declaracionOriginal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private EstadoDeclaracionRts estado;

    /** Tramo de parámetros aplicado (el vigente al último día del trimestre). */
    @Column(name = "parametro_rts_id", nullable = false)
    private Long parametroRtsId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RedondeoRts redondeo;

    @Column(name = "total_computable", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalComputable;

    @Column(name = "cuota_iva", nullable = false, precision = 18, scale = 2)
    private BigDecimal cuotaIva;

    @Column(nullable = false, precision = 18, scale = 2)
    private BigDecimal renta;

    @Column(name = "cuota_total", nullable = false, precision = 18, scale = 2)
    private BigDecimal cuotaTotal;

    @Column(name = "diferencia_iva", precision = 18, scale = 2)
    private BigDecimal diferenciaIva;

    @Column(name = "diferencia_renta", precision = 18, scale = 2)
    private BigDecimal diferenciaRenta;

    @Column(name = "numero_tribu", length = 50)
    private String numeroTribu;

    @Column(name = "fecha_presentacion")
    private LocalDate fechaPresentacion;

    @Column(name = "fecha_pago")
    private LocalDate fechaPago;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cuenta_pago_id")
    @ToString.Exclude
    private CuentaContable cuentaPago;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asiento_cuota_id")
    @ToString.Exclude
    private AsientoContable asientoCuota;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asiento_pago_id")
    @ToString.Exclude
    private AsientoContable asientoPago;

    @Column(name = "motivo_anulacion", length = 300)
    private String motivoAnulacion;

    /** Motivo con el que se confirmó contabilizar con borradores de compra pendientes en el trimestre (T-073), o null. */
    @Column(name = "motivo_borradores", length = 300)
    private String motivoBorradores;

    @Column(name = "fecha_calculo", nullable = false)
    private LocalDateTime fechaCalculo;

    @Column(name = "usuario_id")
    private Integer usuarioId;

    @Column(name = "fecha_modificacion")
    private LocalDateTime fechaModificacion;

    @Column(name = "modificado_por")
    private Integer modificadoPor;

    @OneToMany(mappedBy = "declaracion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @Builder.Default
    @ToString.Exclude
    private List<DeclaracionRtsCategoria> categorias = new ArrayList<>();

    @OneToMany(mappedBy = "declaracion", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    @Builder.Default
    @ToString.Exclude
    private List<DeclaracionRtsLinea> lineas = new ArrayList<>();

    public boolean esRectificativa() {
        return tipo == TipoDeclaracionRts.RECTIFICATIVA;
    }
}
