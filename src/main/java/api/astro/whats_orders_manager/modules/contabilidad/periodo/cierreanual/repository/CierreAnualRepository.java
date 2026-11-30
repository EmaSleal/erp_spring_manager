package api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.repository;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.enums.EstadoCierreAnual;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.cierreanual.model.CierreAnual;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CierreAnualRepository extends JpaRepository<CierreAnual, Long> {

    Optional<CierreAnual> findByAnioAndEstado(int anio, EstadoCierreAnual estado);

    boolean existsByAnioAndEstado(int anio, EstadoCierreAnual estado);

    Optional<CierreAnual> findFirstByEstadoOrderByAnioDesc(EstadoCierreAnual estado);

    List<CierreAnual> findByAnioOrderByFechaCierreDescIdDesc(int anio);

    List<CierreAnual> findAllByOrderByAnioDescFechaCierreDescIdDesc();
}
