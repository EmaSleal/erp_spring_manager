package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.politicas.PoliticaRegimenReporte;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Resultado inmutable del cálculo del D-105 de un rango (T-070). Con estado INCOMPLETO, {@code totalComputable},
 * {@code cuotaIva}, {@code renta}, {@code cuotaTotal} y {@code cuotaRedondeada} son null (solo se muestran los subtotales
 * del {@code resumen}). T-072: {@code cuotaIva} y {@code renta} ya vienen redondeadas una vez según el parámetro {@code redondeo}
 * del tramo; {@code cuotaTotal = cuotaIva + renta} y {@code cuotaRedondeada} es igual a {@code cuotaTotal} (se conserva por
 * compatibilidad con las exportaciones).
 */
public record D105Resultado(
    LocalDate desde,
    LocalDate hasta,
    TramoAplicado tramo,
    List<PoliticaRegimenReporte.Tramo> intervalosSimplificado,
    List<PoliticaRegimenReporte.Tramo> intervalosExcluidos,
    long diasExcluidos,
    boolean tramoCambiaEnRango,
    Estado estado,
    List<Linea> lineas,
    List<ResumenCategoria> resumen,
    BigDecimal totalComputable,
    BigDecimal cuotaIva,
    BigDecimal renta,
    BigDecimal cuotaTotal,
    BigDecimal cuotaRedondeada,
    List<Aviso> avisos,
    long borradoresSinConfirmar) {

    public enum Estado { COMPLETO, INCOMPLETO }

    /** Tipos fijos de aviso. */
    public static final String AVISO_TRAMO_CAMBIA = "TRAMO_CAMBIA_EN_RANGO";
    public static final String AVISO_DIAS_EXCLUIDOS = "DIAS_EXCLUIDOS_POR_REGIMEN";
    public static final String AVISO_SIN_TARIFA = "LINEAS_SIN_TARIFA";
    public static final String AVISO_TARIFA_SIN_CATEGORIA = "TARIFA_SIN_CATEGORIA";
    public static final String AVISO_SIN_TIPO_CAMBIO = "MONEDA_EXTRANJERA_SIN_TIPO_CAMBIO";
    public static final String AVISO_BORRADORES = "BORRADORES_SIN_CONFIRMAR";
    public static final String AVISO_RECORDATORIO = "RECORDATORIO_ALCANCE";

    /** Tramo de parámetros aplicado (el vigente en {@code hasta}). */
    public record TramoAplicado(Long id, LocalDate vigenteDesde, String nota, BigDecimal factorRenta, boolean baseConIva,
                                List<String> cuentas, Map<CategoriaD105, BigDecimal> factores) {
    }

    public record Aviso(String tipo, String mensaje) {
    }

    /** Una línea de CxP del detalle (registro de compras). {@code categoria} es null si no se pudo clasificar. */
    public record Linea(LocalDate fechaComprobante, Long cxpId, String cxpNumero, String proveedorCedula,
                        String proveedorNombre, String regimenProveedor, String numeroComprobante, String claveComprobante,
                        String cuentaCodigo, String cuentaNombre, String codigoTarifa, MonedaFE moneda, BigDecimal tipoCambio,
                        BigDecimal base, BigDecimal iva, BigDecimal baseCrc, BigDecimal ivaCrc, BigDecimal totalCrc,
                        BigDecimal montoComputableCrc, CategoriaD105 categoria, boolean incluida, String motivo,
                        Long lineaId) {
    }

    /** Subtotal por categoría; {@code cuota} = Σ montoComputable × factor con precisión completa (escala ≥ 6, sin redondear). */
    public record ResumenCategoria(CategoriaD105 categoria, long lineas, BigDecimal baseCrc, BigDecimal ivaCrc,
                                   BigDecimal montoComputable, BigDecimal factor, BigDecimal cuota) {
    }
}
