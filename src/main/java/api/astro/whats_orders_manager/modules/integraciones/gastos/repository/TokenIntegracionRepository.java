package api.astro.whats_orders_manager.modules.integraciones.gastos.repository;

import api.astro.whats_orders_manager.modules.integraciones.gastos.model.TokenIntegracion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface TokenIntegracionRepository extends JpaRepository<TokenIntegracion, Long> {

    List<TokenIntegracion> findByActivoTrue();

    List<TokenIntegracion> findAllByOrderByCreadoEnDesc();

    @Modifying
    @Query("UPDATE TokenIntegracion t SET t.ultimoUso = :momento WHERE t.id = :id")
    int registrarUso(@Param("id") Long id, @Param("momento") LocalDateTime momento);
}
