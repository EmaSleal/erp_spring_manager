package api.astro.whats_orders_manager.modules.d105.service;

/**
 * Calcular y contabilizar con borradores de compra pendientes en el trimestre sin la confirmación con motivo (T-073,
 * ADR-087 §6, docs/diseno/DECLARACION_D105.md §7.3). Responde 409 con {@code error=CONFIRMAR_BORRADORES} y la cantidad.
 */
public class BorradoresPendientesException extends DeclaracionRtsConflictoException {

    private final long borradores;

    public BorradoresPendientesException(long borradores) {
        super("Hay " + borradores + " borradores de compra pendientes en el trimestre; confirme con un motivo para contabilizar");
        this.borradores = borradores;
    }

    public long getBorradores() {
        return borradores;
    }
}
