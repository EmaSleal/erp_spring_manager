package api.astro.whats_orders_manager.modules.contabilidad.periodo.prevalidacion;

/**
 * Marca una {@link PrevalidacionCierre} que un usuario con permiso propio puede omitir con motivo auditado
 * (T-073, ADR-087 §5: «cerrar sin D-105»). Las demás prevalidaciones siempre aplican; solo las que implementan esta
 * interfaz se saltan cuando el cierre pide la excepción.
 */
public interface PrevalidacionOmitible extends PrevalidacionCierre {
}
