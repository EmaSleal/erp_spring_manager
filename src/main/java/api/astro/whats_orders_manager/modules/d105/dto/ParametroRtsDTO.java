package api.astro.whats_orders_manager.modules.d105.dto;

import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;
import api.astro.whats_orders_manager.modules.d105.model.RedondeoRts;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Cuerpo de alta y corrección de un tramo de parámetros del D-105 (T-070). {@code baseConIva} es Boolean a propósito:
 * sin valor por defecto, nulo se rechaza. {@code confirmarFactorIgualCat13} confirma de forma explícita que el factor de
 * EXENTAS, 4 % o PROVEEDOR_RTS es igual al de 13 % (queda registrado en la nota).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ParametroRtsDTO {
    private LocalDate vigenteDesde;
    private BigDecimal factorRenta;
    private Boolean baseConIva;
    private List<String> cuentas;
    private Map<CategoriaD105, BigDecimal> factores;
    private String nota;
    private Boolean confirmarFactorIgualCat13;
    /** Obligatorio, sin valor por defecto (T-072). */
    private RedondeoRts redondeo;
}
