package api.astro.whats_orders_manager.modules.d105.repository;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/** Consultas de solo lectura al mayor para conciliar el D-105 (T-070, criterio 14). Sin funciones de reloj de la base. */
@Repository
public interface D105MayorRepository extends JpaRepository<DetalleAsiento, Long> {

    /** Débitos del mayor por código de cuenta (asientos contabilizados con fecha en [desde, hasta]): filas [codigo, Σ debe]. */
    @Query("SELECT d.cuenta.codigo, SUM(d.debe) FROM DetalleAsiento d WHERE d.cuenta.codigo IN :codigos "
        + "AND d.asiento.estado = :estado AND d.asiento.fecha BETWEEN :desde AND :hasta GROUP BY d.cuenta.codigo")
    List<Object[]> debitosPorCuenta(@Param("codigos") Collection<String> codigos, @Param("desde") LocalDate desde,
                                    @Param("hasta") LocalDate hasta, @Param("estado") EstadoAsiento estado);

    /** Débitos en esas cuentas que no vienen de una compra automática (asientos manuales, ajustes...), que explican diferencias. */
    @Query("SELECT d FROM DetalleAsiento d JOIN FETCH d.asiento a JOIN FETCH d.cuenta c WHERE c.codigo IN :codigos "
        + "AND a.estado = :estado AND a.fecha BETWEEN :desde AND :hasta AND a.tipo <> :compra AND d.debe > 0 "
        + "ORDER BY a.fecha, a.numero, c.codigo")
    List<DetalleAsiento> debitosNoAutomaticosDeCompra(@Param("codigos") Collection<String> codigos,
                                                      @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                                      @Param("estado") EstadoAsiento estado,
                                                      @Param("compra") TipoAsiento compra);
}
