package api.astro.whats_orders_manager.modules.d105.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/** Factor de una categoría del D-105 dentro de un tramo de parámetros (T-070). */
@Entity
@Table(name = "parametro_rts_categoria", uniqueConstraints = {
    @UniqueConstraint(name = "uk_parametro_rts_categoria", columnNames = {"parametro_rts_id", "categoria"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ParametroRtsCategoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parametro_rts_id", nullable = false)
    @ToString.Exclude
    private ParametroRts parametro;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoriaD105 categoria;

    @Column(nullable = false, precision = 10, scale = 6)
    private BigDecimal factor;
}
