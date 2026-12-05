package api.astro.whats_orders_manager.modules.contabilidad.service;

import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.PoliticaPeriodoCerrado;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.Pago;
import api.astro.whats_orders_manager.modules.nomina.model.Nomina;
import api.astro.whats_orders_manager.modules.proveedores.model.PagoProveedor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.List;

/**
 * Datos para crear y contabilizar un asiento automático con su tipo y documento de origen (T-079 / P-151,
 * ADR-092, ADR-093), sin pasar nunca por {@link TipoAsiento#MANUAL}.
 */
@Getter
@Builder
public class SolicitudAsientoAutomatico {

    /** Tipo automático del asiento ({@link TipoAsiento#esAutomatico()}). Obligatorio. */
    private final TipoAsiento tipo;

    /** Etiqueta legible del documento de origen (ej. "Declaración D-105 2027-T1"). Obligatoria. */
    private final String origenDocumento;

    /** Fecha contable del asiento. Obligatoria. */
    private final LocalDate fecha;

    /** Fecha original del documento para trazabilidad si se corre de período (opcional). */
    private final LocalDate fechaOriginal;

    /** Política ante período cerrado; si se omite, aplica {@link PoliticaPeriodoCerrado#RECHAZAR}. */
    private final PoliticaPeriodoCerrado politicaPeriodo;

    /** Concepto del asiento (se recorta a 500 caracteres si excede el largo de columna). Obligatorio. */
    private final String concepto;

    /** Líneas de débito y crédito del asiento (al menos 2, cuadradas). Obligatorias. */
    private final List<DetalleAsiento> detalles;

    // ── Referencias tipadas opcionales al documento de origen ────────────────

    private final Factura factura;
    private final NotaFactura notaFactura;
    private final Pago pago;
    private final CuentaPorPagar cuentaPorPagar;
    private final PagoProveedor pagoProveedor;
    private final Nomina nomina;
    private final Long cierreAnualId;
}
