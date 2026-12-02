package api.astro.whats_orders_manager.modules.contabilidad.model;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.Pago;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.nomina.model.Nomina;
import api.astro.whats_orders_manager.modules.proveedores.model.PagoProveedor;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Entidad que representa un asiento contable en el sistema de doble partida.
 * Agrupa un conjunto de movimientos (débitos y créditos) que deben cuadrar.
 * 
 * @author Sistema ERP
 * @version 1.0
 * @since Sprint 5 - Fase 2
 */
@Entity
@Table(name = "asientos_contables", indexes = {
    @Index(name = "idx_asiento_numero", columnList = "numero", unique = true),
    @Index(name = "idx_asiento_fecha", columnList = "fecha"),
    @Index(name = "idx_asiento_tipo", columnList = "tipo"),
    @Index(name = "idx_asiento_estado", columnList = "estado"),
    @Index(name = "idx_asiento_factura", columnList = "factura_id"),
    @Index(name = "idx_asiento_nota_factura", columnList = "nota_factura_id"),
    @Index(name = "idx_asiento_pago", columnList = "pago_id"),
    @Index(name = "idx_asiento_cpp", columnList = "cuenta_por_pagar_id"),
    @Index(name = "idx_asiento_pago_proveedor", columnList = "pago_proveedor_id"),
    @Index(name = "idx_asiento_cierre_anual", columnList = "cierre_anual_id")
})
@Getter
@Setter
@ToString(exclude = {"detalles", "factura", "notaFactura", "pago", "cuentaPorPagar", "pagoProveedor", "nomina",
    "asientoRevertido"})
@AllArgsConstructor
@NoArgsConstructor
@EntityListeners(AuditingEntityListener.class)
@Builder
public class AsientoContable {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long idAsiento;
    
    /**
     * Número consecutivo del asiento (Ej: ASI-2026-0001).
     */
    @Size(max = 50, message = "El número no puede exceder 50 caracteres")
    @Column(unique = true, length = 50)
    private String numero;
    
    /**
     * Fecha del asiento contable.
     */
    @NotNull(message = "La fecha del asiento es obligatoria")
    @Column(nullable = false)
    private LocalDate fecha;

    /** Fecha original del documento cuando el asiento fue corrido por período cerrado (ADR-079 §3b). */
    @Column(name = "fecha_original")
    private LocalDate fechaOriginal;

    /** Motivo del corrimiento al primer período abierto cuando la fecha original cayó en mes cerrado. */
    @Size(max = 300, message = "El motivo del corrimiento no puede exceder 300 caracteres")
    @Column(name = "motivo_corrimiento", length = 300)
    private String motivoCorrimiento;
    
    /**
     * Descripción o concepto del asiento.
     */
    @NotNull(message = "El concepto del asiento es obligatorio")
    @Size(max = 500, message = "El concepto no puede exceder 500 caracteres")
    @Column(nullable = false, length = 500)
    private String concepto;
    
    /**
     * Tipo de asiento (manual, automático, etc.).
     */
    @NotNull(message = "El tipo de asiento es obligatorio")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TipoAsiento tipo = TipoAsiento.MANUAL;
    
    /**
     * Estado del asiento (borrador, contabilizado, anulado).
     */
    @NotNull(message = "El estado del asiento es obligatorio")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoAsiento estado = EstadoAsiento.BORRADOR;
    
    /**
     * Detalles del asiento (líneas de débito y crédito).
     */
    @OneToMany(mappedBy = "asiento", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DetalleAsiento> detalles = new ArrayList<>();
    
    // ==================== REFERENCIAS OPCIONALES ====================
    
    /**
     * Factura relacionada (si el asiento fue generado por una venta).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "factura_id")
    private Factura factura;

    /**
     * Nota de crédito que originó el asiento (reversión al aplicarse una nota aceptada, ADR-037 §4). El asiento sigue
     * ligado también a su factura.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nota_factura_id")
    private NotaFactura notaFactura;
    
    /**
     * Pago relacionado (si el asiento fue generado por un pago).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pago_id")
    private Pago pago;

    /**
     * Cuenta por pagar origen (set when generated from a CPP creation).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cuenta_por_pagar_id")
    private CuentaPorPagar cuentaPorPagar;

    /**
     * Pago a proveedor origen (set when generated from a supplier payment).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pago_proveedor_id")
    private PagoProveedor pagoProveedor;

    /**
     * Nómina origen (set when generated from a payroll run).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nomina_id")
    private Nomina nomina;

    /**
     * Asiento original que este asiento revierte (solo en asientos de reversión).
     * El asiento original nunca se edita ni se borra; se compensa con líneas espejo.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asiento_revertido_id")
    private AsientoContable asientoRevertido;

    /**
     * Cierre anual que originó este asiento (cierre al 31-12, traslado al 01-01 o sus reversiones; ADR-083 §1).
     * Criterio único de exclusión en Estado de Resultados, panel, foto mensual y controles de conciliación.
     */
    @Column(name = "cierre_anual_id")
    private Long cierreAnualId;

    // ==================== AUDITORÍA ====================
    
    @CreatedBy
    @Column(updatable = false)
    private Integer creadoPor;
    
    @CreatedDate
    @Column(updatable = false)
    private LocalDateTime fechaCreacion;
    
    @LastModifiedBy
    @Column
    private Integer modificadoPor;
    
    @LastModifiedDate
    @Column
    private LocalDateTime fechaModificacion;

    private String motivoAnulacion;
    
    // ==================== MÉTODOS DE NEGOCIO ====================
    
    /**
     * Calcula el total del debe (suma de todos los débitos).
     * @return Total del debe
     */
    @Transient
    public BigDecimal getTotalDebe() {
        return detalles.stream()
            .map(DetalleAsiento::getDebe)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
    
    /**
     * Calcula el total del haber (suma de todos los créditos).
     * @return Total del haber
     */
    @Transient
    public BigDecimal getTotalHaber() {
        return detalles.stream()
            .map(DetalleAsiento::getHaber)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
    
    /**
     * Verifica si el asiento está cuadrado (debe = haber).
     * @return true si el total del debe es igual al total del haber
     */
    @Transient
    public boolean estaCuadrado() {
        return getTotalDebe().compareTo(getTotalHaber()) == 0;
    }
    
    /**
     * Verifica si el asiento tiene al menos 2 líneas.
     * @return true si tiene 2 o más detalles
     */
    @Transient
    public boolean tieneDetallesSuficientes() {
        return detalles != null && detalles.size() >= 2;
    }
    
    /**
     * Verifica si el asiento puede ser modificado.
     * @return true si está en estado BORRADOR
     */
    public boolean puedeModificarse() {
        return estado != null && estado.puedeModificarse();
    }
    
    /**
     * Verifica si el asiento puede ser contabilizado.
     * @return true si está cuadrado, tiene detalles suficientes y está en BORRADOR
     */
    public boolean puedeContabilizarse() {
        return estado == EstadoAsiento.BORRADOR 
            && estaCuadrado() 
            && tieneDetallesSuficientes();
    }
    
    /**
     * Motivo por el que este asiento no se puede revertir desde Contabilidad (ADR-023), o null si se
     * puede: debe estar CONTABILIZADO, no ser una reversión, no tener documento de origen vinculado
     * (factura, pago, CxP, pago a proveedor o planilla) y no ser de tipo automático. Un asiento con
     * documento de origen se revierte anulando ese documento.
     * No comprueba si ya fue revertido: eso requiere consultar la base de datos.
     * @return mensaje para el usuario, o null si es reversible
     */
    public String motivoNoReversibleDesdeContabilidad() {
        if (estado != EstadoAsiento.CONTABILIZADO) {
            return "Solo se revierten asientos contabilizados. Estado actual: " + estado;
        }
        if (asientoRevertido != null) {
            return "El asiento " + numero + " es una reversión y no puede revertirse";
        }
        if (cierreAnualId != null) {
            return "Este asiento pertenece a un cierre anual; revierta el cierre anual desde Períodos y cierre";
        }
        if (tipo == TipoAsiento.AUTOMATICO_IMPUESTO) {
            return "Asiento de la declaración D-105: revierta o rectifique desde Contabilidad › D-105";
        }
        String[] documento = documentoOrigen();
        if (documento != null) {
            String destino = documento[0].startsWith("el ") ? "al " + documento[0].substring(3) : "a " + documento[0];
            return "Este asiento pertenece " + destino + " " + documento[1]
                + "; anule " + documento[0] + " para revertirlo";
        }
        if (tipo != null && tipo.esAutomatico()) {
            return "Asiento automático sin documento de origen; no se puede revertir desde Contabilidad";
        }
        return null;
    }
    
    /**
     * Documento de origen vinculado: {nombre con artículo, número}, o null si no tiene.
     */
    private String[] documentoOrigen() {
        if (factura != null) {
            return new String[] {"la factura", factura.getNumeroFactura()};
        }
        if (pago != null) {
            return new String[] {"el pago", pago.getNumeroPago()};
        }
        if (cuentaPorPagar != null) {
            return new String[] {"la cuenta por pagar", cuentaPorPagar.getNumero()};
        }
        if (pagoProveedor != null) {
            return new String[] {"el pago a proveedor", pagoProveedor.getNumero()};
        }
        if (nomina != null) {
            return new String[] {"la planilla", nomina.getNumero()};
        }
        return null;
    }
    
    /**
     * Agrega un detalle al asiento.
     * @param detalle Detalle a agregar
     */
    public void agregarDetalle(DetalleAsiento detalle) {
        detalles.add(detalle);
        detalle.setAsiento(this);
    }
    
    /**
     * Elimina un detalle del asiento.
     * @param detalle Detalle a eliminar
     */
    public void eliminarDetalle(DetalleAsiento detalle) {
        detalles.remove(detalle);
        detalle.setAsiento(null);
    }
    
    /**
     * Limpia todos los detalles del asiento.
     */
    public void limpiarDetalles() {
        detalles.clear();
    }
    
    /**
     * Contabiliza el asiento (cambia estado a CONTABILIZADO).
     * @throws IllegalStateException si no puede contabilizarse
     */
    public void contabilizar() {
        if (!puedeContabilizarse()) {
            throw new IllegalStateException("El asiento no puede ser contabilizado. Verifique que esté cuadrado y tenga al menos 2 líneas.");
        }
        this.estado = EstadoAsiento.CONTABILIZADO;
    }
}
