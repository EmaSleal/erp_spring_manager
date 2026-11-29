package api.astro.whats_orders_manager.modules.contabilidad.periodo.repository;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.EstadoPeriodoContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PeriodoContableRepository extends JpaRepository<PeriodoContable, Long> {

    Optional<PeriodoContable> findByAnioAndMes(int anio, int mes);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PeriodoContable p WHERE p.anio = :anio AND p.mes = :mes")
    Optional<PeriodoContable> findByAnioAndMesForUpdate(@Param("anio") int anio, @Param("mes") int mes);

    boolean existsByAnioAndMesAndEstado(int anio, int mes, EstadoPeriodoContable estado);

    List<PeriodoContable> findByAnioOrderByMesAsc(int anio);

    List<PeriodoContable> findByEstadoOrderByAnioDescMesDesc(EstadoPeriodoContable estado);

    Optional<PeriodoContable> findFirstByEstadoOrderByAnioDescMesDesc(EstadoPeriodoContable estado);
}
