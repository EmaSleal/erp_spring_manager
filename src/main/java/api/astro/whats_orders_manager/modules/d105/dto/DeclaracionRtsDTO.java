package api.astro.whats_orders_manager.modules.d105.dto;

import api.astro.whats_orders_manager.modules.d105.model.DeclaracionRts;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Declaración D-105 tal como la devuelve la API (T-072). Los montos viajan como cadenas (BigDecimal sin notación científica);
 * siempre con 2 decimales; las fechas, en ISO. {@code diferenciaIva}/{@code diferenciaRenta} solo existen en las rectificativas.
 */
public record DeclaracionRtsDTO(Long id, String tipo, Long declaracionOriginalId, String estado, String totalComputable,
                                String cuotaIva, String renta, String cuotaTotal, String diferenciaIva,
                                String diferenciaRenta, String totalAPagar, String numeroTribu, LocalDate fechaPresentacion, LocalDate fechaPago,
                                String cuentaPagoCodigo, Long asientoCuotaId, Long asientoPagoId, LocalDateTime fechaCalculo,
                                String redondeo, String motivoAnulacion, String motivoBorradores) {

    public DeclaracionRtsDTO(Long id, String tipo, Long declaracionOriginalId, String estado, String totalComputable,
                             String cuotaIva, String renta, String cuotaTotal, String diferenciaIva, String diferenciaRenta,
                             String totalAPagar, String numeroTribu, LocalDate fechaPresentacion, LocalDate fechaPago,
                             String cuentaPagoCodigo, Long asientoCuotaId, Long asientoPagoId, LocalDateTime fechaCalculo,
                             String redondeo, String motivoAnulacion) {
        this(id, tipo, declaracionOriginalId, estado, totalComputable, cuotaIva, renta, cuotaTotal, diferenciaIva,
            diferenciaRenta, totalAPagar, numeroTribu, fechaPresentacion, fechaPago, cuentaPagoCodigo, asientoCuotaId,
            asientoPagoId, fechaCalculo, redondeo, motivoAnulacion, null);
    }

    public static DeclaracionRtsDTO de(DeclaracionRts d) {
        return new DeclaracionRtsDTO(d.getId(), d.getTipo().name(),
            d.getDeclaracionOriginal() != null ? d.getDeclaracionOriginal().getId() : null, d.getEstado().name(),
            texto(d.getTotalComputable()), texto(d.getCuotaIva()), texto(d.getRenta()), texto(d.getCuotaTotal()),
            texto(d.getDiferenciaIva()), texto(d.getDiferenciaRenta()), texto(totalAPagar(d)), d.getNumeroTribu(), d.getFechaPresentacion(),
            d.getFechaPago(), d.getCuentaPago() != null ? d.getCuentaPago().getCodigo() : null,
            d.getAsientoCuota() != null ? d.getAsientoCuota().getIdAsiento() : null,
            d.getAsientoPago() != null ? d.getAsientoPago().getIdAsiento() : null, d.getFechaCalculo(),
            d.getRedondeo().name(), d.getMotivoAnulacion(), d.getMotivoBorradores());
    }

    /** Total neto a pagar: cuota IVA + renta (original) o diferencia IVA + diferencia renta (rectificativa); negativo = a favor. */
    public static BigDecimal totalAPagar(DeclaracionRts d) {
        return d.esRectificativa() ? d.getDiferenciaIva().add(d.getDiferenciaRenta()) : d.getCuotaIva().add(d.getRenta());
    }

    /** A 2 decimales siempre (los montos declarados ya vienen redondeados a colones o céntimos; no se pierde nada). */
    public static String texto(BigDecimal v) {
        return v == null ? null : v.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
