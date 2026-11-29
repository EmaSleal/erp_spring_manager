package api.astro.whats_orders_manager.modules.contabilidad.periodo.repository;

import api.astro.whats_orders_manager.modules.contabilidad.periodo.model.PeriodoContableFoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PeriodoContableFotoRepository extends JpaRepository<PeriodoContableFoto, Long> {

    List<PeriodoContableFoto> findByPeriodoIdOrderByEsTotalGeneralAscCuentaCodigoAsc(Long periodoId);

    void deleteByPeriodoId(Long periodoId);
}
