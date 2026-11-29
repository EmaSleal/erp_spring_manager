package api.astro.whats_orders_manager.modules.contabilidad.periodo.repository;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableHistorial;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

/**
 * Repositorio append-only para {@link PeriodoContableHistorial}: solo expone inserción y lecturas
 * (sin UPDATE ni DELETE desde la aplicación, ADR-079 §1d).
 */
@org.springframework.stereotype.Repository
public interface PeriodoContableHistorialRepository extends Repository<PeriodoContableHistorial, Long> {

    PeriodoContableHistorial save(PeriodoContableHistorial historial);

    @Query("SELECT h FROM PeriodoContableHistorial h JOIN FETCH h.periodo p " +
           "WHERE p.id = :periodoId ORDER BY h.fechaHora DESC, h.id DESC")
    List<PeriodoContableHistorial> findByPeriodoIdOrderByFechaHoraDescIdDesc(@Param("periodoId") Long periodoId);

    @Query("SELECT h FROM PeriodoContableHistorial h JOIN FETCH h.periodo p ORDER BY h.fechaHora DESC, h.id DESC")
    List<PeriodoContableHistorial> findAllWithPeriodoOrderByFechaHoraDescIdDesc();
}
