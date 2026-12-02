package api.astro.whats_orders_manager.modules.d105.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import api.astro.whats_orders_manager.modules.d105.model.RedondeoRts;
import api.astro.whats_orders_manager.modules.d105.service.ParametroRtsService.TramoEstado;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tramo de parámetros tal como lo devuelve la API (T-070). {@code factores} trae las seis categorías que tenga cargadas,
 * en el orden del enum. {@code vigente}: rige hoy; {@code proximo}: el primer tramo futuro; {@code editable}/{@code bloqueo}
 * como en el régimen tributario.
 */
public record ParametroRtsVistaDTO(Long id, @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate vigenteDesde,
                                   BigDecimal factorRenta, boolean baseConIva, String nota, List<String> cuentas,
                                   Map<CategoriaD105, BigDecimal> factores, Integer usuarioId, LocalDateTime fechaRegistro,
                                   boolean vigente, boolean proximo, boolean editable, String bloqueo,
                                   RedondeoRts redondeo) {

    public static ParametroRtsVistaDTO de(TramoEstado e) {
        return de(e.tramo(), e.vigente(), e.proximo(), e.editable(), e.bloqueo());
    }

    public static ParametroRtsVistaDTO de(ParametroRts t, boolean vigente, boolean proximo, boolean editable, String bloqueo) {
        Map<CategoriaD105, BigDecimal> factores = new LinkedHashMap<>();
        for (CategoriaD105 c : CategoriaD105.ordenadas()) {
            BigDecimal f = t.factorDe(c);
            if (f != null) {
                factores.put(c, f);
            }
        }
        return new ParametroRtsVistaDTO(t.getId(), t.getVigenteDesde(), t.getFactorRenta(), t.isBaseConIva(), t.getNota(),
            t.codigosCuentas(), factores, t.getUsuarioId(), t.getFechaRegistro(), vigente, proximo, editable, bloqueo, t.getRedondeo());
    }
}
