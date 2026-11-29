package api.astro.whats_orders_manager.shared.secuencia;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Secuencia por tipo de documento y año (ADR-081 §1).
 *
 * <p>La implementación de la aplicación es {@link SecuenciaServiceJpa}: corre dentro de la transacción del documento,
 * así que si esa transacción se revierte el número no se consume.
 */
public interface SecuenciaService {

    /**
     * Siguiente posición de la secuencia {@code tipo} en {@code anio} (la primera es 1).
     */
    int siguiente(String tipo, int anio);

    /**
     * Secuencia en memoria, sin base de datos, para pruebas unitarias que construyen los servicios a mano.
     */
    static SecuenciaService enMemoria() {
        Map<String, Integer> ultimos = new ConcurrentHashMap<>();
        return (tipo, anio) -> ultimos.merge(tipo + "/" + anio, 1, Integer::sum);
    }
}
