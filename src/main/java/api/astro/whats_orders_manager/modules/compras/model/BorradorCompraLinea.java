package api.astro.whats_orders_manager.modules.compras.model;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/** Línea de un borrador de compra tal como la envió el bot (T-071): la tarifa puede faltar; no lleva cuenta ni tratamiento. */
@Entity
@Table(name = "borrador_compra_linea")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "borrador")
public class BorradorCompraLinea {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "borrador_compra_id", nullable = false)
    private BorradorCompra borrador;

    @Column(name = "numero_linea", nullable = false)
    private int numeroLinea;

    @Column(length = 300)
    private String descripcion;

    @Column(name = "tarifa_codigo", length = 2)
    private String tarifaCodigo;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal base;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal iva;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal total;
}
