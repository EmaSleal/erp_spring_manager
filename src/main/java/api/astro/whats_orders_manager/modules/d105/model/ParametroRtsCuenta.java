package api.astro.whats_orders_manager.modules.d105.model;

import jakarta.persistence.*;
import lombok.*;

/** Cuenta contable raíz (código) bajo la cual las compras cuentan para el D-105 en un tramo de parámetros (T-070). */
@Entity
@Table(name = "parametro_rts_cuenta", uniqueConstraints = {
    @UniqueConstraint(name = "uk_parametro_rts_cuenta", columnNames = {"parametro_rts_id", "codigo_raiz"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ParametroRtsCuenta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parametro_rts_id", nullable = false)
    @ToString.Exclude
    private ParametroRts parametro;

    @Column(name = "codigo_raiz", nullable = false, length = 30)
    private String codigoRaiz;
}
