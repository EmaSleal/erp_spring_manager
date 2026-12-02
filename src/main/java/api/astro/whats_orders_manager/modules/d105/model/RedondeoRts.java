package api.astro.whats_orders_manager.modules.d105.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Regla de redondeo del monto declarado en el D-105 (T-072, ADR-087), parámetro de cada tramo sin valor por defecto.
 * Se aplica una sola vez por impuesto (cuota IVA y renta por separado), nunca por línea ni por categoría.
 */
public enum RedondeoRts {

    /** A colones enteros, mitad hacia arriba. */
    COLONES(0),
    /** A céntimos (2 decimales), mitad hacia arriba. */
    CENTIMOS(2);

    private final int escala;

    RedondeoRts(int escala) {
        this.escala = escala;
    }

    public BigDecimal redondear(BigDecimal monto) {
        return monto.setScale(escala, RoundingMode.HALF_UP);
    }
}
