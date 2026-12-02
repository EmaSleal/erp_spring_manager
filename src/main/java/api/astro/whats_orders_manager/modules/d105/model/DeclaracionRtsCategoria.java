package api.astro.whats_orders_manager.modules.d105.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/** Una categoría del D-105 congelada con la declaración; {@code cuota} guarda la precisión completa (escala ≥ 6), sin redondear. */
@Entity
@Table(name = "declaracion_rts_categoria", uniqueConstraints = {
    @UniqueConstraint(name = "uk_declaracion_rts_categoria", columnNames = {"declaracion_rts_id", "categoria"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeclaracionRtsCategoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "declaracion_rts_id", nullable = false)
    @ToString.Exclude
    private DeclaracionRts declaracion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoriaD105 categoria;

    @Column(nullable = false)
    private int lineas;

    @Column(name = "base_crc", nullable = false, precision = 18, scale = 2)
    private BigDecimal baseCrc;

    @Column(name = "iva_crc", nullable = false, precision = 18, scale = 2)
    private BigDecimal ivaCrc;

    @Column(name = "monto_computable", nullable = false, precision = 18, scale = 2)
    private BigDecimal montoComputable;

    @Column(nullable = false, precision = 10, scale = 6)
    private BigDecimal factor;

    @Column(nullable = false, precision = 28, scale = 8)
    private BigDecimal cuota;
}
