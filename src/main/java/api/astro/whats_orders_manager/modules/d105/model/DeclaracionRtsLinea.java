package api.astro.whats_orders_manager.modules.d105.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/**
 * Línea de CxP evaluada al congelar la declaración: qué entró (y con qué monto computable) y qué quedó fuera con su motivo.
 * Sin llave foránea a {@code cuenta_pagar_linea}: el rastro de lo declarado no depende de que esa línea siga existiendo.
 */
@Entity
@Table(name = "declaracion_rts_linea")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeclaracionRtsLinea {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "declaracion_rts_id", nullable = false)
    @ToString.Exclude
    private DeclaracionRts declaracion;

    @Column(name = "cxp_id", nullable = false)
    private Long cxpId;

    @Column(name = "cxp_linea_id", nullable = false)
    private Long cxpLineaId;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CategoriaD105 categoria;

    @Column(name = "monto_computable", precision = 18, scale = 2)
    private BigDecimal montoComputable;

    @Column(nullable = false)
    private boolean incluida;

    @Column(length = 200)
    private String motivo;
}
