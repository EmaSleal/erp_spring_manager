package api.astro.whats_orders_manager.modules.contabilidad.exportacion;

import api.astro.whats_orders_manager.modules.contabilidad.exportacion.PaqueteContableDatos.ResumenD105;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Resumen de la declaración D-105 para la hoja «D-105» del paquete contable (T-073, ADR-082 §2). Lo implementa el módulo
 * d105; la exportación no depende de sus detalles y, sin implementación o sin declaración, el paquete no lleva la hoja.
 */
public interface ProveedorResumenD105 {

    /** El resumen de la declaración vigente del trimestre que termina con el último mes del rango, si lo hay. */
    Optional<ResumenD105> resumenDelUltimoMes(LocalDate desde, LocalDate hasta);
}
