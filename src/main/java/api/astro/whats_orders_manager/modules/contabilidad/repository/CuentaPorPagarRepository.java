package api.astro.whats_orders_manager.modules.contabilidad.repository;

import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.proveedores.model.OrdenCompra;
import api.astro.whats_orders_manager.modules.proveedores.model.Proveedor;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface CuentaPorPagarRepository extends JpaRepository<CuentaPorPagar, Long> {

    /**
     * Monto (total con IVA), moneda y tipo de cambio de las CxP no anuladas cuya fecha (la del comprobante o, si no tiene, la
     * de registro) cae en [desde, hasta]. Alimenta el acumulado de compras del tope del RTS (T-056).
     */
    @Query("SELECT c.monto, c.moneda, c.tipoCambio FROM CuentaPorPagar c WHERE c.estado <> :anulada "
        + "AND COALESCE(c.fechaComprobante, c.fechaEmision) BETWEEN :desde AND :hasta")
    List<Object[]> montosParaTope(java.time.LocalDate desde, java.time.LocalDate hasta, EstadoCuentaPorPagar anulada);

    List<CuentaPorPagar> findByProveedorOrderByFechaVencimientoAsc(Proveedor proveedor);

    List<CuentaPorPagar> findByEstadoOrderByFechaVencimientoAsc(EstadoCuentaPorPagar estado);

    List<CuentaPorPagar> findByEstadoInOrderByFechaVencimientoAsc(List<EstadoCuentaPorPagar> estados);

    @Query("SELECT c FROM CuentaPorPagar c WHERE c.estado IN ('PENDIENTE', 'PARCIAL') AND c.fechaVencimiento < :hoy ORDER BY c.fechaVencimiento ASC")
    List<CuentaPorPagar> findVencidas(LocalDate hoy);

    /**
     * Las CxP de la orden de compra (excepto las del estado indicado, ANULADA) con lectura bloqueante: lo facturado que
     * se calcula con ellas es lo último confirmado aunque la transacción ya tenga una instantánea anterior (T-053).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CuentaPorPagar c WHERE c.ordenCompra = :ordenCompra AND c.estado <> :estado")
    List<CuentaPorPagar> findByOrdenCompraAndEstadoNotForUpdate(OrdenCompra ordenCompra, EstadoCuentaPorPagar estado);

    /** Las CxP de la orden de compra, anuladas incluidas, de la más antigua a la más reciente (T-053). */
    List<CuentaPorPagar> findByOrdenCompraOrderByIdAsc(OrdenCompra ordenCompra);

    /** Id del proveedor de la CxP sin cargar la entidad (para bloquear primero al proveedor, T-052). */
    @Query("SELECT c.proveedor.id FROM CuentaPorPagar c WHERE c.id = :id")
    Optional<Long> findProveedorId(Long id);

    /** La CxP con bloqueo de escritura (SELECT ... FOR UPDATE): estado y saldo leídos tras el bloqueo son los vigentes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CuentaPorPagar c WHERE c.id = :id")
    Optional<CuentaPorPagar> findByIdForUpdate(Long id);

    /** ¿El proveedor ya tiene una CxP no anulada con ese comprobante normalizado? (T-052) */
    boolean existsByProveedorAndComprobanteNormalizado(Proveedor proveedor, String comprobanteNormalizado);

    /** CxP no anulada del proveedor con ese comprobante normalizado (T-071: 409 del endpoint de gastos_entradas). */
    Optional<CuentaPorPagar> findFirstByProveedorAndComprobanteNormalizado(Proveedor proveedor, String comprobanteNormalizado);

    /** CxP con esa clave de comprobante en un estado distinto del indicado (ANULADA) (T-071: 409 por clave repetida). */
    Optional<CuentaPorPagar> findFirstByClaveComprobanteAndEstadoNot(String claveComprobante, EstadoCuentaPorPagar estado);

    /** Las CxP del proveedor que cuentan para su saldo: todas menos las del estado indicado (ANULADA). */
    List<CuentaPorPagar> findByProveedorAndEstadoNot(Proveedor proveedor, EstadoCuentaPorPagar estado);

    /** Listado con proveedor y orden de compra ya cargados, para armar DTO sin cargas diferidas (T-052). */
    @Query("SELECT c FROM CuentaPorPagar c JOIN FETCH c.proveedor LEFT JOIN FETCH c.ordenCompra ORDER BY c.id DESC")
    List<CuentaPorPagar> findAllConRelaciones();

    @Query("SELECT c FROM CuentaPorPagar c JOIN FETCH c.proveedor LEFT JOIN FETCH c.ordenCompra "
         + "WHERE c.estado = :estado ORDER BY c.fechaVencimiento ASC")
    List<CuentaPorPagar> findByEstadoConRelaciones(EstadoCuentaPorPagar estado);

    @Query("SELECT c FROM CuentaPorPagar c JOIN FETCH c.proveedor LEFT JOIN FETCH c.ordenCompra "
         + "WHERE c.estado IN ('PENDIENTE', 'PARCIAL') AND c.fechaVencimiento < :hoy ORDER BY c.fechaVencimiento ASC")
    List<CuentaPorPagar> findVencidasConRelaciones(LocalDate hoy);

    /** T-068: compras no anuladas cuya fecha de comprobante (o de emisión, si falta) cae en el rango. */
    @Query("SELECT c FROM CuentaPorPagar c WHERE c.estado <> :anulada "
        + "AND COALESCE(c.fechaComprobante, c.fechaEmision) BETWEEN :desde AND :hasta ORDER BY c.id")
    List<CuentaPorPagar> findParaIvaPorTarifa(LocalDate desde, LocalDate hasta, EstadoCuentaPorPagar anulada);
}
