package api.astro.whats_orders_manager.modules.facturacion.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicInsert;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Entidad ConfiguracionFacturacion
 * Almacena la configuración para el módulo de facturación.
 * Solo debe existir un registro activo en la base de datos.
 * 
 * @author Astro Dev Team
 * @version 1.0
 * @since Sprint 2 - Fase 2
 */
@Entity
@DynamicInsert
@Table(name = "configuracion_facturacion")
@Data
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class ConfiguracionFacturacion implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    /**
     * Serie de la factura (ej: F001, FV01, etc.)
     */
    @Size(max = 10, message = "La serie no puede exceder 10 caracteres")
    @Column(name = "serie_factura", length = 10)
    private String serieFactura = "F001";

    /**
     * Número inicial desde donde comenzar la numeración
     */
    @Column(name = "numero_inicial")
    private Integer numeroInicial = 1;

    /**
     * Número actual de factura (auto-incrementable)
     */
    @NotNull(message = "El número actual es obligatorio")
    @Column(name = "numero_actual", nullable = false)
    private Integer numeroActual = 1;

    /**
     * Prefijo opcional para el número de factura (ej: FAC-, INV-)
     */
    @Size(max = 10, message = "El prefijo no puede exceder 10 caracteres")
    @Column(name = "prefijo_factura", length = 10)
    private String prefijoFactura;

    // ADR-009 (T-006): sin campo "igv" (heredado del IGV peruano, 18 %). La tarifa
    // general de IVA es el parámetro FACTURA_IVA_PORCENTAJE; la columna se eliminó en V24.

    /**
     * Código de moneda (ISO 4217: PEN, USD, EUR, etc.)
     */
    @NotNull(message = "La moneda es obligatoria")
    @Size(min = 3, max = 3, message = "La moneda debe ser un código de 3 letras")
    @Column(name = "moneda", length = 3, nullable = false)
    private String moneda = "PEN";

    /**
     * Símbolo de la moneda (S/, $, €, etc.)
     */
    @Size(max = 5, message = "El símbolo no puede exceder 5 caracteres")
    @Column(name = "simbolo_moneda", length = 5)
    private String simboloMoneda = "₡";

    /**
     * Términos y condiciones que aparecerán en la factura
     */
    @Column(name = "terminos_condiciones", columnDefinition = "TEXT")
    private String terminosCondiciones;

    /**
     * Nota de pie de página en la factura
     */
    @Size(max = 500, message = "La nota no puede exceder 500 caracteres")
    @Column(name = "nota_pie_pagina", length = 500)
    private String notaPiePagina;

    /**
     * Indica si el IGV está incluido en el precio del producto
     * true = Precio incluye IGV
     * false = Precio + IGV
     */
    @Column(name = "incluir_igv_en_precio")
    private Boolean incluirIgvEnPrecio = true;

    /**
     * Formato del número de factura
     * Opciones: SERIE-NUMERO, PREFIJO-SERIE-NUMERO, etc.
     */
    @Size(max = 50, message = "El formato no puede exceder 50 caracteres")
    @Column(name = "formato_numero", length = 50)
    private String formatoNumero = "{serie}-{numero}";

    /**
     * Cantidad de decimales para los montos
     */
    @Column(name = "decimales")
    private Integer decimales = 2;

    /**
     * T-059 (ADR-078): título del PDF de la venta del régimen simplificado. Vive solo en la base (V64): la columna es
     * NOT NULL con el texto inicial como DEFAULT, y @DynamicInsert no envía el null para que una fila nueva lo reciba de
     * la base. El guardado exige la palabra «Factura» (ConfiguracionFacturacionServiceImpl.validarConfiguracion).
     */
    @Column(name = "pdf_rts_titulo", length = 120, nullable = false)
    private String pdfRtsTitulo;

    /** T-059 (ADR-078): leyenda opcional del PDF del régimen simplificado, junto al total. NULL = sin leyenda. */
    @Column(name = "pdf_rts_leyenda", length = 300)
    private String pdfRtsLeyenda;

    /**
     * Indica si esta configuración está activa
     * Solo debe haber una configuración activa
     */
    @Column(name = "activo", nullable = false)
    private Boolean activo = true;

    /**
     * Campos de auditoría - Spring Data JPA
     */
    @CreatedDate
    @Column(name = "createDate", updatable = false)
    private LocalDateTime createDate;

    @LastModifiedDate
    @Column(name = "updateDate")
    private LocalDateTime updateDate;

    @CreatedBy
    @Column(name = "createBy", updatable = false)
    private Integer createBy;

    @LastModifiedBy
    @Column(name = "updateBy")
    private Integer updateBy;

    /**
     * Callback antes de persistir
     */
    @PrePersist
    protected void onCreate() {
        if (this.activo == null) {
            this.activo = true;
        }
        if (this.numeroActual == null) {
            this.numeroActual = this.numeroInicial != null ? this.numeroInicial : 1;
        }
    }

    /**
     * Formatea un consecutivo de factura según el formato, serie y prefijo activos (T-077, ADR-092/093).
     * El consecutivo nunca sale de {@code numeroActual}: lo entrega {@code SecuenciaService} con bloqueo de fila.
     *
     * @param consecutivo Consecutivo entero a formatear (p. ej. 41 → {@code FA-00041})
     * @return Número de factura formateado
     */
    public String formatearNumeroFactura(int consecutivo) {
        String plantilla = (formatoNumero != null && !formatoNumero.isBlank()) ? formatoNumero : "{serie}-{numero}";
        String numero = String.format("%05d", consecutivo);
        return plantilla
                .replace("{serie}", serieFactura != null ? serieFactura : "")
                .replace("{prefijo}", prefijoFactura != null ? prefijoFactura : "")
                .replace("{numero}", numero);
    }

    /**
     * Devuelve una copia separada de la entidad con {@code numeroActual} sincronizado desde la secuencia,
     * para lecturas sin ensuciar la instancia administrada por JPA.
     */
    public ConfiguracionFacturacion conNumeroActual(int nuevoNumeroActual) {
        return new ConfiguracionFacturacion(
                id, serieFactura, numeroInicial, nuevoNumeroActual, prefijoFactura,
                moneda, simboloMoneda, terminosCondiciones, notaPiePagina,
                incluirIgvEnPrecio, formatoNumero, decimales, pdfRtsTitulo, pdfRtsLeyenda,
                activo, createDate, updateDate, createBy, updateBy);
    }

    // ADR-009 (T-006): el cálculo de IVA de ventas vive solo en CalculadoraImpuestoService.
    // Se eliminaron calcularIgv/calcularTotal, que sumaban el IGV sobre el subtotal.

    /**
     * Método helper para verificar si tiene términos y condiciones
     */
    public boolean tieneTerminos() {
        return terminosCondiciones != null && !terminosCondiciones.trim().isEmpty();
    }

    /**
     * Método helper para verificar si tiene nota de pie de página
     */
    public boolean tieneNotaPie() {
        return notaPiePagina != null && !notaPiePagina.trim().isEmpty();
    }

    /**
     * Override toString para logging y debugging
     */
    @Override
    public String toString() {
        return "ConfiguracionFacturacion{" +
                "id=" + id +
                ", serieFactura='" + serieFactura + '\'' +
                ", numeroActual=" + numeroActual +
                ", moneda='" + moneda + '\'' +
                ", activo=" + activo +
                '}';
    }
}
