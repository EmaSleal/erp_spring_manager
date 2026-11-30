package api.astro.whats_orders_manager.modules.integraciones.gastos.repository;

import api.astro.whats_orders_manager.modules.integraciones.gastos.model.CompraOrigenExterno;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CompraOrigenExternoRepository extends JpaRepository<CompraOrigenExterno, Long> {

    Optional<CompraOrigenExterno> findByOrigenExternoAndOrigenExternoId(String origenExterno, String origenExternoId);
}
