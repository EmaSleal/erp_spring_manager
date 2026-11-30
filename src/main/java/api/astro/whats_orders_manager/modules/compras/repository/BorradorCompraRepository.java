package api.astro.whats_orders_manager.modules.compras.repository;

import api.astro.whats_orders_manager.modules.compras.model.BorradorCompra;
import api.astro.whats_orders_manager.modules.compras.model.EstadoBorradorCompra;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface BorradorCompraRepository extends JpaRepository<BorradorCompra, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BorradorCompra b WHERE b.id = :id")
    Optional<BorradorCompra> findByIdForUpdate(@Param("id") Long id);

    /**
     * Borradores cuya fecha de referencia (la del comprobante o, si no hay, la de recepción) cae en el rango, con un estado
     * opcional (null = todos); los más recientes primero.
     */
    @Query("SELECT b FROM BorradorCompra b WHERE COALESCE(b.fechaComprobante, b.fechaRecepcion) BETWEEN :desde AND :hasta"
        + " AND (:estado IS NULL OR b.estado = :estado) ORDER BY b.creadoEn DESC, b.id DESC")
    List<BorradorCompra> buscar(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                @Param("estado") EstadoBorradorCompra estado);

    /** PENDIENTES por la fecha del comprobante o, si no hay, la de recepción (T-071 criterio 14, ADR-077 §4). */
    @Query("SELECT COUNT(b) FROM BorradorCompra b WHERE b.estado = :estado"
        + " AND COALESCE(b.fechaComprobante, b.fechaRecepcion) BETWEEN :desde AND :hasta")
    long contarPorEstadoEnRango(@Param("estado") EstadoBorradorCompra estado, @Param("desde") LocalDate desde,
                                @Param("hasta") LocalDate hasta);
}
