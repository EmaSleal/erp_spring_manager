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
     * Última posición ya emitida de la secuencia {@code tipo} en {@code anio} (0 si todavía no existe).
     */
    int ultimoActual(String tipo, int anio);

    /**
     * Verifica bajo bloqueo exclusivo que {@code nuevoUltimo} no sea menor que la última posición emitida y adelanta la
     * secuencia hasta ese valor (nunca retrocede).
     *
     * @throws IllegalArgumentException si {@code nuevoUltimo < 0}
     * @throws IllegalStateException    si {@code nuevoUltimo} es menor que la última posición ya emitida
     */
    int adelantarA(String tipo, int anio, int nuevoUltimo);

    /**
     * Secuencia en memoria, sin base de datos, para pruebas unitarias que construyen los servicios a mano.
     */
    static SecuenciaService enMemoria() {
        Map<String, Integer> ultimos = new ConcurrentHashMap<>();
        return new SecuenciaService() {
            @Override
            public int siguiente(String tipo, int anio) {
                return ultimos.merge(tipo + "/" + anio, 1, Integer::sum);
            }

            @Override
            public int ultimoActual(String tipo, int anio) {
                return ultimos.getOrDefault(tipo + "/" + anio, 0);
            }

            @Override
            public int adelantarA(String tipo, int anio, int nuevoUltimo) {
                if (nuevoUltimo < 0) {
                    throw new IllegalArgumentException("El valor mínimo de la secuencia no puede ser negativo");
                }
                return ultimos.compute(tipo + "/" + anio, (clave, actual) -> {
                    int vigente = actual == null ? 0 : actual;
                    if (nuevoUltimo < vigente) {
                        throw new IllegalStateException(
                                "No se puede retroceder la numeración: ya se emitieron documentos hasta el consecutivo "
                                        + vigente + " (el próximo debe ser al menos " + (vigente + 1) + ")");
                    }
                    return Math.max(vigente, nuevoUltimo);
                });
            }
        };
    }
}
