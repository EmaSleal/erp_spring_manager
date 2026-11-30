package api.astro.whats_orders_manager.modules.d105.service;

import api.astro.whats_orders_manager.modules.d105.model.CategoriaD105;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Conciliación al pie del D-105 (T-070, criterio 14). (a) Σ del detalle incluido por categoría frente al resumen.
 * (b) Σ del detalle por cuenta frente a los débitos del mayor en esas cuentas. El monto comparado del detalle es el monto
 * computable en colones de las líneas incluidas ({@link #MONTO_COMPARADO}).
 */
public record D105Conciliacion(
    boolean detalleCuadraConResumen,
    List<FilaCategoria> categorias,
    List<FilaCuenta> cuentas,
    BigDecimal totalDetalle,
    BigDecimal totalMayor,
    BigDecimal diferenciaMayor,
    List<AsientoExplicativo> asientosQueExplican) {

    public static final String MONTO_COMPARADO =
        "Se compara el monto computable en colones de las líneas incluidas (base con IVA o sin IVA, según el tramo) "
            + "contra los débitos de los asientos contabilizados en esas mismas cuentas";
    public static final String NOTA_FECHAS =
        "Los asientos de compra pueden quedar fechados en el primer período abierto (ADR-079), por lo que un corrimiento "
            + "de fecha puede explicar diferencias; el débito del mayor incluye además el IVA no acreditable que la compra "
            + "cargó a la cuenta";

    public record FilaCategoria(CategoriaD105 categoria, BigDecimal resumen, BigDecimal detalle, BigDecimal diferencia) {
    }

    public record FilaCuenta(String cuentaCodigo, String cuentaNombre, BigDecimal detalle, BigDecimal mayor,
                             BigDecimal diferencia) {
    }

    public record AsientoExplicativo(String numero, LocalDate fecha, String tipo, String concepto, String cuentaCodigo,
                                     BigDecimal debe) {
    }
}
