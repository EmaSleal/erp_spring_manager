package api.astro.whats_orders_manager.shared.secuencia;

import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Session;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Secuencia con bloqueo pesimista de su fila en {@code secuencias_documento} (ADR-081 §1), el mismo patrón que el
 * consecutivo de Hacienda (ADR-043).
 *
 * <p>Corre en la transacción del llamador ({@link Propagation#MANDATORY}): la fila queda bloqueada con
 * {@code SELECT ... FOR UPDATE} hasta el commit del documento, de modo que otra transacción espera y luego lee el valor
 * ya incrementado; si el documento se revierte, el incremento también.
 *
 * <p>Si la fila no existe se crea con un {@code INSERT ... ON DUPLICATE KEY UPDATE} que no cambia nada cuando otra
 * transacción la creó antes: toma el bloqueo exclusivo de la fila en los dos casos, sin el bloqueo de hueco de un
 * {@code SELECT ... FOR UPDATE} sobre una fila inexistente (que con dos altas a la vez termina en interbloqueo). Después
 * se relee con bloqueo. Fuera de MySQL (H2 de las pruebas, sin esa sintaxis) se usa un {@code INSERT ... SELECT}
 * con {@code NOT EXISTS}, equivalente sin concurrencia real.
 */
@Component
@Slf4j
public class SecuenciaServiceJpa implements SecuenciaService {

    private static final String CREAR_SI_FALTA_MYSQL = "INSERT INTO secuencias_documento (tipo, anio, ultimo) "
        + "VALUES (?1, ?2, 0) ON DUPLICATE KEY UPDATE ultimo = ultimo";
    private static final String CREAR_SI_FALTA_PORTABLE = "INSERT INTO secuencias_documento (tipo, anio, ultimo) "
        + "SELECT ?1, ?2, 0 FROM (VALUES (0)) AS uno (x) WHERE NOT EXISTS "
        + "(SELECT 1 FROM secuencias_documento WHERE tipo = ?1 AND anio = ?2)";

    @PersistenceContext
    private EntityManager entityManager;

    private volatile Boolean mysql;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int siguiente(String tipo, int anio) {
        SecuenciaDocumento.Clave clave = new SecuenciaDocumento.Clave(tipo, anio);
        SecuenciaDocumento fila = entityManager.find(SecuenciaDocumento.class, clave);
        if (fila == null) {
            entityManager.createNativeQuery(esMysql() ? CREAR_SI_FALTA_MYSQL : CREAR_SI_FALTA_PORTABLE)
                .setParameter(1, tipo)
                .setParameter(2, anio)
                // la fila nueva no depende de cambios pendientes del llamador: no se adelanta su flush
                .setFlushMode(FlushModeType.COMMIT)
                .executeUpdate();
            fila = entityManager.find(SecuenciaDocumento.class, clave, LockModeType.PESSIMISTIC_WRITE);
        } else if (entityManager.getLockMode(fila) != LockModeType.PESSIMISTIC_WRITE) {
            // releída con SELECT ... FOR UPDATE: una lectura sin bloqueo puede traer un valor ya superado
            entityManager.refresh(fila, LockModeType.PESSIMISTIC_WRITE);
        }
        // Con la fila ya bloqueada en esta transacción, el valor en memoria es el vigente (nadie más puede cambiarlo)
        int siguiente = fila.avanzar();
        log.debug("Secuencia {} {} → {}", tipo, anio, siguiente);
        return siguiente;
    }

    private boolean esMysql() {
        Boolean valor = mysql;
        if (valor == null) {
            valor = entityManager.unwrap(Session.class).doReturningWork(
                c -> c.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("mysql"));
            mysql = valor;
        }
        return valor;
    }
}
