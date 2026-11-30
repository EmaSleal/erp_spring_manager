package api.astro.whats_orders_manager.modules.compras.dto;

import api.astro.whats_orders_manager.modules.compras.model.MotivoBorradorCompra;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** Datos con que una integración crea un borrador de compra (T-071). {@code proveedorId} es null si no se encontró. */
public record NuevoBorradorCompra(
    String origenExterno,
    String origenExternoId,
    LocalDateTime recibidoEn,
    String identificacion,
    String nombreProveedor,
    Long proveedorId,
    String claveComprobante,
    String consecutivo,
    LocalDate fechaComprobante,
    String moneda,
    BigDecimal subtotal,
    BigDecimal descuento,
    BigDecimal iva,
    BigDecimal total,
    List<Linea> lineas,
    Set<MotivoBorradorCompra> motivos,
    String observacion,
    String datosJson
) {
    public record Linea(String descripcion, String tarifaCodigo, BigDecimal base, BigDecimal iva, BigDecimal total) {
    }
}
