package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.dto;

import java.math.BigDecimal;
import java.util.List;

/** Estado, vista previa, condiciones y acciones del panel «Cierre anual AAAA» (ADR-080 §5). */
public record CierreAnualResumenDTO(
    int anio,
    boolean vigente,
    Long cierreVigenteId,
    String asientoCierreNumero,
    String asientoTrasladoNumero,
    boolean puedeCerrar,
    boolean puedeRevertir,
    List<String> bloqueantes,
    List<CierreAnualMesEstadoDTO> meses,
    List<CierreAnualCuentaPreviewDTO> cuentasResultado,
    BigDecimal totalIngresos,
    BigDecimal totalEgresos,
    BigDecimal resultadoNeto,
    String cuentaResultadoCodigo,
    String cuentaResultadoNombre,
    String cuentaRetenidasCodigo,
    String cuentaRetenidasNombre,
    List<CierreAnualHistorialDTO> historial
) {}
