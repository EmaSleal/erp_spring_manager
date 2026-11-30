package api.astro.whats_orders_manager.modules.compras.model;

import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.proveedores.model.Proveedor;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Borrador de compra (T-071, ADR-077 §4): lo que envió el bot gastos_entradas y no pudo registrarse como compra. No genera
 * asiento, CxP, tope ni D-105 hasta que se confirma en el ERP; confirmado o descartado ya no se modifica. Guarda los datos
 * recibidos (también el JSON original), la foto y los motivos de la lista cerrada del contrato.
 */
@Entity
@Table(name = "borrador_compra", uniqueConstraints = {
    @UniqueConstraint(name = "uk_borrador_compra_origen", columnNames = {"origen_externo", "origen_externo_id"})
}, indexes = {
    @Index(name = "idx_borrador_compra_estado_fecha", columnList = "estado, fecha_comprobante")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"lineas", "proveedor", "cuentaPorPagar", "datosJson"})
public class BorradorCompra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    @Builder.Default
    private EstadoBorradorCompra estado = EstadoBorradorCompra.PENDIENTE;

    @Column(name = "origen_externo", nullable = false, length = 40)
    private String origenExterno;

    @Column(name = "origen_externo_id", nullable = false, length = 128)
    private String origenExternoId;

    /** Momento en que el bot recibió el mensaje, en la zona de la aplicación. */
    @Column(name = "recibido_en", nullable = false)
    private LocalDateTime recibidoEn;

    /** Fecha de {@link #recibidoEn}: se usa para el conteo del D-105 cuando no hay fecha del comprobante. */
    @Column(name = "fecha_recepcion", nullable = false)
    private LocalDate fechaRecepcion;

    @Column(length = 12)
    private String identificacion;

    @Column(name = "nombre_proveedor", nullable = false, length = 200)
    private String nombreProveedor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proveedor_id")
    @JsonIgnore
    private Proveedor proveedor;

    @Column(name = "clave_comprobante", length = 50)
    private String claveComprobante;

    @Column(length = 20)
    private String consecutivo;

    @Column(name = "fecha_comprobante")
    private LocalDate fechaComprobante;

    @Column(nullable = false, length = 3)
    private String moneda;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal descuento;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal iva;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal total;

    /** Motivos separados por coma, en el orden del contrato; vacío si el borrador nació de un rechazo de la compra. */
    @Column(nullable = false, length = 300)
    private String motivos;

    /** Mensaje fijo del ERP cuando la compra fue rechazada por una regla que no es un motivo del contrato. */
    @Column(length = 300)
    private String observacion;

    @Column(name = "datos_json", nullable = false, columnDefinition = "TEXT")
    @JsonIgnore
    private String datosJson;

    /** Foto de la factura: ruta relativa al directorio de uploads (borradores-compra/<id>/<UUID>.<ext>). */
    @Column(name = "adjunto_ruta", length = 120)
    private String adjuntoRuta;

    @Column(name = "adjunto_nombre_original", length = 255)
    private String adjuntoNombreOriginal;

    @Column(name = "adjunto_tipo", length = 100)
    private String adjuntoTipo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cuenta_por_pagar_id")
    @JsonIgnore
    private CuentaPorPagar cuentaPorPagar;

    @Column(name = "motivo_descarte", length = 300)
    private String motivoDescarte;

    @Column(name = "resuelto_por_id")
    private Integer resueltoPorId;

    @Column(name = "resuelto_en")
    private LocalDateTime resueltoEn;

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @OneToMany(mappedBy = "borrador", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("numeroLinea ASC")
    @Builder.Default
    private List<BorradorCompraLinea> lineas = new ArrayList<>();

    public Set<MotivoBorradorCompra> getMotivosSet() {
        if (motivos == null || motivos.isBlank()) {
            return EnumSet.noneOf(MotivoBorradorCompra.class);
        }
        return Arrays.stream(motivos.split(",")).map(String::trim).map(MotivoBorradorCompra::valueOf)
            .collect(Collectors.toCollection(() -> EnumSet.noneOf(MotivoBorradorCompra.class)));
    }

    public void setMotivosSet(Set<MotivoBorradorCompra> m) {
        this.motivos = m.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }

    public boolean esPendiente() {
        return estado == EstadoBorradorCompra.PENDIENTE;
    }
}
