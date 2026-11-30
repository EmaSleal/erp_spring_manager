package api.astro.whats_orders_manager.modules.contabilidad.repository;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Repositorio para la entidad AsientoContable.
 * Gestiona los asientos contables del sistema de doble partida.
 * 
 * @author Sistema ERP
 * @version 1.0
 * @since Sprint 5 - Fase 2
 */
@Repository
public interface AsientoContableRepository extends JpaRepository<AsientoContable, Long> {
    
    /**
     * Busca un asiento por su número único.
     * @param numero Número del asiento
     * @return Asiento si existe
     */
    Optional<AsientoContable> findByNumero(String numero);
    
    /**
     * Verifica si existe un asiento con el número dado.
     * @param numero Número a verificar
     * @return true si existe
     */
    boolean existsByNumero(String numero);
    
    /**
     * Busca asientos por fecha.
     * @param fecha Fecha del asiento
     * @return Lista de asientos en la fecha
     */
    List<AsientoContable> findByFecha(LocalDate fecha);
    
    /**
     * Busca asientos en un rango de fechas.
     * @param fechaInicio Fecha de inicio
     * @param fechaFin Fecha de fin
     * @return Lista de asientos en el rango
     */
    @Query("SELECT a FROM AsientoContable a WHERE a.fecha BETWEEN :fechaInicio AND :fechaFin ORDER BY a.fecha, a.numero")
    List<AsientoContable> findByFechaBetween(@Param("fechaInicio") LocalDate fechaInicio, 
                                              @Param("fechaFin") LocalDate fechaFin);
    
    /**
     * Busca asientos por tipo.
     * @param tipo Tipo de asiento
     * @return Lista de asientos del tipo
     */
    List<AsientoContable> findByTipo(TipoAsiento tipo);
    
    /**
     * Busca asientos por estado.
     * @param estado Estado del asiento
     * @return Lista de asientos en ese estado
     */
    List<AsientoContable> findByEstado(EstadoAsiento estado);
    
    /**
     * Busca asientos por estado con paginación.
     * @param estado Estado del asiento
     * @param pageable Configuración de paginación
     * @return Página de asientos
     */
    Page<AsientoContable> findByEstado(EstadoAsiento estado, Pageable pageable);
    
    /**
     * Busca asientos por estado y rango de fechas.
     * @param estado Estado del asiento
     * @param fechaInicio Fecha de inicio
     * @param fechaFin Fecha de fin
     * @return Lista de asientos que cumplen los criterios
     */
    @Query("SELECT a FROM AsientoContable a WHERE a.estado = :estado " +
           "AND a.fecha BETWEEN :fechaInicio AND :fechaFin ORDER BY a.fecha DESC")
    List<AsientoContable> findByEstadoAndFechaBetween(@Param("estado") EstadoAsiento estado,
                                                       @Param("fechaInicio") LocalDate fechaInicio,
                                                       @Param("fechaFin") LocalDate fechaFin);
    
    /**
     * Busca asientos relacionados con una factura.
     * @param facturaId ID de la factura
     * @return Lista de asientos de la factura
     */
    /** Asiento de reversión originado por una nota de crédito (T-042); el FK vive en el asiento. */
    Optional<AsientoContable> findFirstByNotaFactura_IdOrderByIdAsientoAsc(Long idNota);

    @Query("SELECT a FROM AsientoContable a WHERE a.factura.idFactura = :facturaId")
    List<AsientoContable> findByFacturaId(@Param("facturaId") Long facturaId);
    
    /**
     * Busca asientos relacionados con un pago.
     * @param pagoId ID del pago
     * @return Lista de asientos del pago
     */
    @Query("SELECT a FROM AsientoContable a WHERE a.pago.idPago = :pagoId")
    List<AsientoContable> findByPagoId(@Param("pagoId") Long pagoId);
    
    /**
     * Busca asientos por concepto (búsqueda parcial).
     * @param concepto Concepto o parte del concepto
     * @return Lista de asientos que coinciden
     */
    @Query("SELECT a FROM AsientoContable a WHERE LOWER(a.concepto) LIKE LOWER(CONCAT('%', :concepto, '%')) ORDER BY a.fecha DESC")
    List<AsientoContable> findByConceptoContaining(@Param("concepto") String concepto);
    
    /**
     * Busca todos los asientos ordenados por fecha descendente.
     * @param pageable Configuración de paginación
     * @return Página de asientos
     */
    Page<AsientoContable> findAllByOrderByFechaDesc(Pageable pageable);
    
    /**
     * Cuenta asientos por estado.
     * @param estado Estado del asiento
     * @return Cantidad de asientos
     */
    Long countByEstado(EstadoAsiento estado);
    
    /**
     * Cuenta asientos en un rango de fechas.
     * @param fechaInicio Fecha de inicio
     * @param fechaFin Fecha de fin
     * @return Cantidad de asientos
     */
    @Query("SELECT COUNT(a) FROM AsientoContable a WHERE a.fecha BETWEEN :fechaInicio AND :fechaFin")
    Long countByFechaBetween(@Param("fechaInicio") LocalDate fechaInicio, 
                             @Param("fechaFin") LocalDate fechaFin);

    @Query("SELECT COUNT(a) FROM AsientoContable a WHERE a.estado = :estado AND a.fecha BETWEEN :fechaInicio AND :fechaFin")
    long countByEstadoAndFechaBetween(@Param("estado") EstadoAsiento estado,
                                      @Param("fechaInicio") LocalDate fechaInicio,
                                      @Param("fechaFin") LocalDate fechaFin);

    @Query("SELECT MIN(a.fecha) FROM AsientoContable a")
    Optional<LocalDate> findMinFechaAsiento();
    
    /**
     * Busca asientos del mes actual.
     * @param anio Año
     * @param mes Mes (1-12)
     * @return Lista de asientos del mes
     */
    @Query("SELECT a FROM AsientoContable a WHERE YEAR(a.fecha) = :anio AND MONTH(a.fecha) = :mes " +
           "ORDER BY a.fecha, a.numero")
    List<AsientoContable> findAsientosDelMes(@Param("anio") int anio, @Param("mes") int mes);
    
    /**
     * Busca asientos contabilizados en un período.
     * @param fechaInicio Fecha de inicio
     * @param fechaFin Fecha de fin
     * @return Lista de asientos contabilizados
     */
    @Query("SELECT a FROM AsientoContable a WHERE a.estado = 'CONTABILIZADO' " +
           "AND a.fecha BETWEEN :fechaInicio AND :fechaFin ORDER BY a.fecha, a.numero")
    List<AsientoContable> findAsientosContabilizados(@Param("fechaInicio") LocalDate fechaInicio,
                                                      @Param("fechaFin") LocalDate fechaFin);
    
    /**
     * Verifica si existe un asiento de venta vigente para una factura.
     * Vigente: no es una reversión y no ha sido revertido por otro asiento.
     * @param facturaId ID de la factura
     * @return true si existe
     */
    @Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END " +
           "FROM AsientoContable a WHERE a.factura.idFactura = :facturaId AND a.tipo = 'AUTOMATICO_VENTA' " +
           "AND a.asientoRevertido IS NULL " +
           "AND NOT EXISTS (SELECT r FROM AsientoContable r WHERE r.asientoRevertido = a)")
    boolean existeAsientoVentaParaFactura(@Param("facturaId") Long facturaId);
    
    /**
     * Verifica si existe un asiento de cobro vigente para un pago.
     * Vigente: no es una reversión y no ha sido revertido por otro asiento.
     * @param pagoId ID del pago
     * @return true si existe
     */
    @Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END " +
           "FROM AsientoContable a WHERE a.pago.idPago = :pagoId AND a.tipo = 'AUTOMATICO_PAGO' " +
           "AND a.asientoRevertido IS NULL " +
           "AND NOT EXISTS (SELECT r FROM AsientoContable r WHERE r.asientoRevertido = a)")
    boolean existeAsientoPagoParaPago(@Param("pagoId") Long pagoId);

    /**
     * Obtiene los asientos de venta vigentes (contabilizados, no revertidos) de una factura.
     * @param facturaId ID de la factura
     * @return Lista de asientos vigentes (normalmente uno)
     */
    @Query("SELECT a FROM AsientoContable a WHERE a.factura.idFactura = :facturaId AND a.tipo = 'AUTOMATICO_VENTA' " +
           "AND a.estado = 'CONTABILIZADO' AND a.asientoRevertido IS NULL " +
           "AND NOT EXISTS (SELECT r FROM AsientoContable r WHERE r.asientoRevertido = a)")
    List<AsientoContable> findAsientosVentaVigentes(@Param("facturaId") Long facturaId);

    /**
     * Obtiene los asientos de cobro vigentes (contabilizados, no revertidos) de un pago.
     * @param pagoId ID del pago
     * @return Lista de asientos vigentes (normalmente uno)
     */
    @Query("SELECT a FROM AsientoContable a WHERE a.pago.idPago = :pagoId AND a.tipo = 'AUTOMATICO_PAGO' " +
           "AND a.estado = 'CONTABILIZADO' AND a.asientoRevertido IS NULL " +
           "AND NOT EXISTS (SELECT r FROM AsientoContable r WHERE r.asientoRevertido = a)")
    List<AsientoContable> findAsientosPagoVigentes(@Param("pagoId") Long pagoId);

    /**
     * Asientos vigentes (contabilizados, no reversiones y no revertidos) de un pago a proveedor (ADR-011).
     * @param pagoProveedorId ID del pago a proveedor
     * @return Lista de asientos vigentes (normalmente uno)
     */
    @Query("SELECT a FROM AsientoContable a WHERE a.pagoProveedor.id = :pagoProveedorId " +
           "AND a.tipo = 'AUTOMATICO_GASTO' " +
           "AND a.estado = 'CONTABILIZADO' AND a.asientoRevertido IS NULL " +
           "AND NOT EXISTS (SELECT r FROM AsientoContable r WHERE r.asientoRevertido = a)")
    List<AsientoContable> findAsientosPagoProveedorVigentes(@Param("pagoProveedorId") Long pagoProveedorId);

    /**
     * Asientos de compra vigentes (contabilizados, no reversiones y no revertidos) de una cuenta por pagar (T-052).
     * @param cuentaPorPagarId ID de la CxP
     * @return Lista de asientos vigentes (normalmente uno; vacía en las CxP heredadas sin asiento)
     */
    @Query("SELECT a FROM AsientoContable a WHERE a.cuentaPorPagar.id = :cuentaPorPagarId " +
           "AND a.tipo = 'AUTOMATICO_COMPRA' " +
           "AND a.estado = 'CONTABILIZADO' AND a.asientoRevertido IS NULL " +
           "AND NOT EXISTS (SELECT r FROM AsientoContable r WHERE r.asientoRevertido = a)")
    List<AsientoContable> findAsientosCompraVigentes(@Param("cuentaPorPagarId") Long cuentaPorPagarId);

    /**
     * Verifica si un asiento ya fue revertido por otro asiento.
     * @param idAsiento ID del asiento original
     * @return true si existe un asiento de reversión que lo referencia
     */
    boolean existsByAsientoRevertidoIdAsiento(Long idAsiento);

    /**
     * Asiento de reversión que referencia a otro asiento (ADR-023: como máximo uno).
     * @param idAsiento ID del asiento original
     * @return la reversión, si existe
     */
    Optional<AsientoContable> findFirstByAsientoRevertidoIdAsiento(Long idAsiento);

    /**
     * Verifica si una factura tiene algún asiento contabilizado vinculado.
     * @param facturaId ID de la factura
     * @return true si existe al menos uno
     */
    @Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END " +
           "FROM AsientoContable a WHERE a.factura.idFactura = :facturaId AND a.estado = 'CONTABILIZADO'")
    boolean existeAsientoContabilizadoParaFactura(@Param("facturaId") Long facturaId);

    /**
     * Verifica si un pago tiene algún asiento contabilizado vinculado.
     * @param pagoId ID del pago
     * @return true si existe al menos uno
     */
    @Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END " +
           "FROM AsientoContable a WHERE a.pago.idPago = :pagoId AND a.estado = 'CONTABILIZADO'")
    boolean existeAsientoContabilizadoParaPago(@Param("pagoId") Long pagoId);
    
    /**
     * Busca asientos borradores antiguos (para limpieza).
     * @param fechaLimite Fecha límite
     * @return Lista de borradores antiguos
     */
    @Query("SELECT a FROM AsientoContable a WHERE a.estado = 'BORRADOR' " +
           "AND a.fechaCreacion < :fechaLimite")
    List<AsientoContable> findBorradoresAntiguos(@Param("fechaLimite") LocalDate fechaLimite);

    /**
     * T-068: facturas cuyo asiento de venta (CONTABILIZADO, no una reversión) está fechado en el rango: el débito fiscal
     * bruto del mes. Se excluyen solo las ventas revertidas por otro motivo que una nota de crédito (anulación de la
     * factura, o regeneración al editar montos, donde el asiento nuevo sí cuenta). La reversión espejo de las notas de
     * crédito históricas lleva la nota enlazada ({@code notaFactura}); esa nota se resta en su mes de atribución y no se
     * debe descontar dos veces.
     */
    @Query("SELECT DISTINCT a.factura FROM AsientoContable a WHERE a.tipo = 'AUTOMATICO_VENTA' " +
           "AND a.estado = 'CONTABILIZADO' AND a.fecha BETWEEN :fechaInicio AND :fechaFin " +
           "AND a.asientoRevertido IS NULL AND a.factura IS NOT NULL " +
           "AND NOT EXISTS (SELECT r FROM AsientoContable r WHERE r.asientoRevertido = a AND r.notaFactura IS NULL)")
    List<api.astro.whats_orders_manager.modules.facturacion.model.Factura> findFacturasConVentaVigente(
        @Param("fechaInicio") LocalDate fechaInicio, @Param("fechaFin") LocalDate fechaFin);

    /** T-069 (ADR-083 §2): conteo de asientos operativos (sin cierre anual) por estado en un rango. */
    long countByEstadoAndFechaBetweenAndCierreAnualIdIsNull(EstadoAsiento estado, LocalDate desde, LocalDate hasta);

    /** T-069: conteo de asientos operativos (sin cierre anual) en un rango, sin distinguir estado. */
    long countByFechaBetweenAndCierreAnualIdIsNull(LocalDate desde, LocalDate hasta);

    /** T-069: primera fecha de asiento operativo (sin cierre anual) dentro de un rango. */
    @Query("SELECT MIN(a.fecha) FROM AsientoContable a " +
           "WHERE a.fecha BETWEEN :desde AND :hasta AND a.cierreAnualId IS NULL")
    Optional<LocalDate> findMinFechaOperativaEnRango(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);
}
