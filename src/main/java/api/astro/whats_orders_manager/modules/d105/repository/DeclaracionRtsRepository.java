package api.astro.whats_orders_manager.modules.d105.repository;

import api.astro.whats_orders_manager.modules.d105.model.DeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.EstadoDeclaracionRts;
import api.astro.whats_orders_manager.modules.d105.model.TipoDeclaracionRts;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DeclaracionRtsRepository extends JpaRepository<DeclaracionRts, Long> {

    /** Todas las declaraciones del trimestre, de la más antigua a la más reciente. */
    List<DeclaracionRts> findByAnioAndTrimestreOrderByIdAsc(int anio, int trimestre);

    boolean existsByAnioAndTrimestreAndTipoAndEstadoNot(int anio, int trimestre, TipoDeclaracionRts tipo,
                                                         EstadoDeclaracionRts estado);

    /** Si hay una declaración del tipo y con alguno de los estados indicados (T-073: el bloqueo del cierre). */
    boolean existsByAnioAndTrimestreAndTipoAndEstadoIn(int anio, int trimestre, TipoDeclaracionRts tipo,
                                                       Collection<EstadoDeclaracionRts> estados);

    /** Declaraciones en alguno de los estados (T-073: P-145 revisa las presentadas o pagadas). */
    List<DeclaracionRts> findByEstadoIn(Collection<EstadoDeclaracionRts> estados);

    /** Fila bloqueada para escritura: dos acciones sobre la misma declaración se serializan. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DeclaracionRts d WHERE d.id = :id")
    Optional<DeclaracionRts> findParaActualizar(@Param("id") Long id);

    /** Saldo deudor (debe − haber) de una cuenta en los asientos indicados. */
    @Query("SELECT COALESCE(SUM(d.debe), 0) - COALESCE(SUM(d.haber), 0) FROM DetalleAsiento d "
        + "WHERE d.asiento.idAsiento IN :asientos AND d.cuenta.idCuenta = :cuenta")
    BigDecimal saldoDeudor(@Param("asientos") Collection<Long> asientos, @Param("cuenta") Long cuenta);
}
