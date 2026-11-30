package api.astro.whats_orders_manager.modules.d105.repository;

import api.astro.whats_orders_manager.modules.d105.model.ParametroRts;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface ParametroRtsRepository extends JpaRepository<ParametroRts, Long> {

    /** Todos los tramos, del más antiguo al más reciente, con sus factores y cuentas cargados. */
    @EntityGraph(attributePaths = {"categorias", "cuentas"})
    List<ParametroRts> findAllByOrderByVigenteDesdeAsc();

    /** El tramo de mayor inicio menor o igual a la fecha, con sus factores y cuentas cargados. */
    @EntityGraph(attributePaths = {"categorias", "cuentas"})
    Optional<ParametroRts> findFirstByVigenteDesdeLessThanEqualOrderByVigenteDesdeDesc(LocalDate fecha);

    boolean existsByVigenteDesdeGreaterThanAndVigenteDesdeLessThanEqual(LocalDate despuesDe, LocalDate hasta);

    boolean existsByVigenteDesde(LocalDate vigenteDesde);

    @EntityGraph(attributePaths = {"categorias", "cuentas"})
    Optional<ParametroRts> findWithDetalleById(Long id);
}
