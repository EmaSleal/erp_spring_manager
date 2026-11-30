package api.astro.whats_orders_manager.modules.d105.repository;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/** Consulta de solo lectura de las líneas de CxP para el D-105 (T-070). */
@Repository
public interface D105LineaRepository extends JpaRepository<CuentaPorPagarLinea, Long> {

    /**
     * Líneas de las CxP no anuladas cuya fecha (la del comprobante o, si no tiene, la de registro) cae en [desde, hasta],
     * con la CxP, el proveedor y la cuenta contable cargados.
     */
    @Query("SELECT l FROM CuentaPorPagarLinea l JOIN FETCH l.cuentaPorPagar c JOIN FETCH c.proveedor "
        + "JOIN FETCH l.cuentaContable WHERE c.estado <> :anulada "
        + "AND COALESCE(c.fechaComprobante, c.fechaEmision) BETWEEN :desde AND :hasta ORDER BY c.id, l.numeroLinea")
    List<CuentaPorPagarLinea> findParaD105(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                           @Param("anulada") EstadoCuentaPorPagar anulada);
}
