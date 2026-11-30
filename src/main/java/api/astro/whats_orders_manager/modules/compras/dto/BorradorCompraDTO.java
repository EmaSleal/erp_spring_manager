package api.astro.whats_orders_manager.modules.compras.dto;

import api.astro.whats_orders_manager.modules.compras.model.BorradorCompra;
import api.astro.whats_orders_manager.modules.compras.model.MotivoBorradorCompra;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Borrador de compra para la pantalla (T-071): lista y detalle. Sin el JSON original ni la ruta del archivo. */
public record BorradorCompraDTO(
    Long id,
    String estado,
    LocalDateTime recibidoEn,
    String identificacion,
    String nombreProveedor,
    ProveedorResumen proveedor,
    String claveComprobante,
    String consecutivo,
    LocalDate fechaComprobante,
    String moneda,
    BigDecimal subtotal,
    BigDecimal descuento,
    BigDecimal iva,
    BigDecimal total,
    List<String> motivos,
    String observacion,
    boolean tieneFoto,
    Long cuentaPorPagarId,
    String numeroCuentaPorPagar,
    String motivoDescarte,
    LocalDateTime resueltoEn,
    List<Linea> lineas
) {
    public record ProveedorResumen(Long id, String nombre, String cedula, String regimenHacienda) {
    }

    public record Linea(int numero, String descripcion, String tarifaCodigo, BigDecimal base, BigDecimal iva, BigDecimal total) {
    }

    public static BorradorCompraDTO de(BorradorCompra b, boolean conLineas) {
        var p = b.getProveedor();
        var cxp = b.getCuentaPorPagar();
        return new BorradorCompraDTO(b.getId(), b.getEstado().name(), b.getRecibidoEn(), b.getIdentificacion(),
            b.getNombreProveedor(),
            p == null ? null : new ProveedorResumen(p.getId(), p.getNombre(), p.getCedula(),
                p.getRegimenHacienda() == null ? null : p.getRegimenHacienda().name()),
            b.getClaveComprobante(), b.getConsecutivo(), b.getFechaComprobante(), b.getMoneda(), b.getSubtotal(),
            b.getDescuento(), b.getIva(), b.getTotal(),
            b.getMotivosSet().stream().map(MotivoBorradorCompra::name).toList(), b.getObservacion(),
            b.getAdjuntoRuta() != null, cxp == null ? null : cxp.getId(), cxp == null ? null : cxp.getNumero(),
            b.getMotivoDescarte(), b.getResueltoEn(),
            conLineas ? b.getLineas().stream().map(l -> new Linea(l.getNumeroLinea(), l.getDescripcion(), l.getTarifaCodigo(),
                l.getBase(), l.getIva(), l.getTotal())).toList() : List.of());
    }
}
