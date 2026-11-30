package api.astro.whats_orders_manager.modules.integraciones.gastos.contrato;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Cuerpo {@code datos} del contrato gastos_entradas v1 ya validado contra el esquema (§3). Los campos opcionales del contrato
 * son null cuando el bot los envía como null. {@code datosJson} es el JSON recibido tal cual, para guardarlo en el borrador.
 */
public record SolicitudCompraGastos(
    int version,
    String origenId,
    OffsetDateTime recibidoEn,
    String clave,
    String consecutivo,
    LocalDate fecha,
    String moneda,
    String identificacion,
    String nombreProveedor,
    BigDecimal subtotal,
    BigDecimal descuento,
    BigDecimal iva,
    BigDecimal total,
    List<Linea> lineas,
    String datosJson
) {
    public record Linea(String descripcion, String tarifaCodigo, BigDecimal base, BigDecimal iva, BigDecimal total) {
    }
}
