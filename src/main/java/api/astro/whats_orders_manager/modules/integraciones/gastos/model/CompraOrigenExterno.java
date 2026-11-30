package api.astro.whats_orders_manager.modules.integraciones.gastos.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Idempotencia de las compras que llegan de un sistema externo (T-071 criterio 10, contrato gastos_entradas §4): una fila por
 * (origen_externo, origen_externo_id) con índice único, compartida por la CxP y el borrador. Se inserta en la misma transacción
 * que crea la CxP o el borrador, así que dos peticiones concurrentes con el mismo origen producen una sola de las dos; la
 * respuesta guardada es la que se devuelve con 200 en un reintento.
 */
@Entity
@Table(name = "compra_origen_externo", uniqueConstraints = {
    @UniqueConstraint(name = "uk_compra_origen_externo", columnNames = {"origen_externo", "origen_externo_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CompraOrigenExterno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "origen_externo", nullable = false, length = 40)
    private String origenExterno;

    @Column(name = "origen_externo_id", nullable = false, length = 128)
    private String origenExternoId;

    /** REGISTRADA o BORRADOR. */
    @Column(nullable = false, length = 12)
    private String estado;

    @Column(name = "cuenta_por_pagar_id")
    private Long cuentaPorPagarId;

    @Column(name = "borrador_compra_id")
    private Long borradorCompraId;

    /** Cuerpo JSON de la respuesta 201 original. */
    @Column(nullable = false, length = 2000)
    private String respuesta;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;
}
