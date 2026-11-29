package api.astro.whats_orders_manager.modules.contabilidad.service;

import api.astro.whats_orders_manager.modules.configuracion.model.CuentaBancaria;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.enums.TipoCuenta;
import api.astro.whats_orders_manager.modules.contabilidad.model.AsientoContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagarLinea;
import api.astro.whats_orders_manager.modules.contabilidad.model.DetalleAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.model.ParametroContable;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.PoliticaPeriodoCerrado;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.AsientoContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.DetalleAsientoRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.ParametroContableRepository;
import api.astro.whats_orders_manager.modules.cliente.model.Cliente;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.electronica.util.HoraFiscal;
import api.astro.whats_orders_manager.modules.facturacion.enums.CodigoReferenciaNota;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.NotaFactura;
import api.astro.whats_orders_manager.modules.facturacion.model.Pago;
import api.astro.whats_orders_manager.modules.facturacion.model.SaldoFavorCliente;
import api.astro.whats_orders_manager.modules.facturacion.util.CalculoAplicacionSaldoFavor;
import api.astro.whats_orders_manager.modules.facturacion.util.CalculoDevolucionSaldoFavor;
import api.astro.whats_orders_manager.modules.facturacion.model.DevolucionSaldoFavor;
import api.astro.whats_orders_manager.modules.facturacion.util.ConversionMoneda;
import api.astro.whats_orders_manager.modules.nomina.model.DetalleNomina;
import api.astro.whats_orders_manager.modules.nomina.model.Nomina;
import api.astro.whats_orders_manager.modules.proveedores.model.PagoProveedor;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Servicio para la gestión de asientos contables.
 * Maneja la lógica de negocio para el registro de partida doble.
 * 
 * @author Sistema ERP
 * @version 1.0
 * @since Sprint 5 - Fase 2
 */
@Service
@Slf4j
@Transactional(readOnly = true)
public class AsientoContableService {
    
    private final AsientoContableRepository asientoRepository;
    private final DetalleAsientoRepository detalleRepository;
    private final CuentaContableRepository cuentaRepository;
    private final ParametroContableRepository parametroContableRepository;
    private final Clock clock;
    private final ValidadorPeriodoAsiento validadorPeriodo;
    private final NumeracionDocumentos numeracion;

    @Autowired
    public AsientoContableService(AsientoContableRepository asientoRepository, DetalleAsientoRepository detalleRepository,
            CuentaContableRepository cuentaRepository, ParametroContableRepository parametroContableRepository,
            @Nullable Clock clock, @Nullable ValidadorPeriodoAsiento validadorPeriodo,
            @Nullable NumeracionDocumentos numeracion) {
        this.asientoRepository = asientoRepository; this.detalleRepository = detalleRepository;
        this.cuentaRepository = cuentaRepository; this.parametroContableRepository = parametroContableRepository;
        this.clock = clock != null ? clock : Clock.system(HoraFiscal.ZONA);
        this.validadorPeriodo = validadorPeriodo != null ? validadorPeriodo : ValidadorPeriodoAsiento.sinCierres();
        this.numeracion = numeracion != null ? numeracion : NumeracionDocumentos.enMemoria();
    }

    public AsientoContableService(AsientoContableRepository asientoRepository, DetalleAsientoRepository detalleRepository,
            CuentaContableRepository cuentaRepository, ParametroContableRepository parametroContableRepository,
            @Nullable Clock clock, @Nullable ValidadorPeriodoAsiento validadorPeriodo) {
        this(asientoRepository, detalleRepository, cuentaRepository, parametroContableRepository, clock,
            validadorPeriodo, null);
    }

    public AsientoContableService(AsientoContableRepository asientoRepository, DetalleAsientoRepository detalleRepository,
            CuentaContableRepository cuentaRepository, ParametroContableRepository parametroContableRepository) {
        this(asientoRepository, detalleRepository, cuentaRepository, parametroContableRepository,
            Clock.system(HoraFiscal.ZONA), ValidadorPeriodoAsiento.sinCierres());
    }
    
    /**
     * Obtiene todos los asientos con paginación.
     * @param pageable Configuración de paginación
     * @return Página de asientos
     */
    public Page<AsientoContable> obtenerTodos(Pageable pageable) {
        log.debug("Obteniendo todos los asientos");
        return asientoRepository.findAllByOrderByFechaDesc(pageable);
    }
    
    /**
     * Busca un asiento por ID.
     * @param id ID del asiento
     * @return Asiento si existe
     */
    public Optional<AsientoContable> obtenerPorId(Long id) {
        log.debug("Buscando asiento con ID: {}", id);
        return asientoRepository.findById(id);
    }
    
    /**
     * Busca un asiento por número.
     * @param numero Número del asiento
     * @return Asiento si existe
     */
    public Optional<AsientoContable> obtenerPorNumero(String numero) {
        log.debug("Buscando asiento con número: {}", numero);
        return asientoRepository.findByNumero(numero);
    }
    
    /**
     * Obtiene asientos por estado.
     * @param estado Estado del asiento
     * @param pageable Configuración de paginación
     * @return Página de asientos
     */
    public Page<AsientoContable> obtenerPorEstado(EstadoAsiento estado, Pageable pageable) {
        log.debug("Obteniendo asientos con estado: {}", estado);
        return asientoRepository.findByEstado(estado, pageable);
    }
    
    /**
     * Obtiene asientos en un rango de fechas.
     * @param fechaInicio Fecha de inicio
     * @param fechaFin Fecha de fin
     * @return Lista de asientos
     */
    public List<AsientoContable> obtenerPorPeriodo(LocalDate fechaInicio, LocalDate fechaFin) {
        log.debug("Obteniendo asientos entre {} y {}", fechaInicio, fechaFin);
        return asientoRepository.findByFechaBetween(fechaInicio, fechaFin);
    }
    
    /**
     * Obtiene asientos contabilizados en un período.
     * @param fechaInicio Fecha de inicio
     * @param fechaFin Fecha de fin
     * @return Lista de asientos contabilizados
     */
    public List<AsientoContable> obtenerContabilizadosPorPeriodo(LocalDate fechaInicio, LocalDate fechaFin) {
        log.debug("Obteniendo asientos contabilizados entre {} y {}", fechaInicio, fechaFin);
        return asientoRepository.findAsientosContabilizados(fechaInicio, fechaFin);
    }
    
    /**
     * Obtiene asientos relacionados con una factura.
     * @param facturaId ID de la factura
     * @return Lista de asientos
     */
    public List<AsientoContable> obtenerPorFactura(Long facturaId) {
        log.debug("Obteniendo asientos de factura ID: {}", facturaId);
        return asientoRepository.findByFacturaId(facturaId);
    }
    
    /**
     * Obtiene asientos relacionados con un pago.
     * @param pagoId ID del pago
     * @return Lista de asientos
     */
    public List<AsientoContable> obtenerPorPago(Long pagoId) {
        log.debug("Obteniendo asientos de pago ID: {}", pagoId);
        return asientoRepository.findByPagoId(pagoId);
    }
    
    /**
     * Busca asientos por concepto.
     * @param concepto Concepto o parte del concepto
     * @return Lista de asientos que coinciden
     */
    public List<AsientoContable> buscarPorConcepto(String concepto) {
        log.debug("Buscando asientos con concepto: {}", concepto);
        return asientoRepository.findByConceptoContaining(concepto);
    }
    
    /**
     * Crea un nuevo asiento contable en borrador.
     * @param asiento Asiento a crear
     * @return Asiento creado
     */
    @Transactional
    public AsientoContable crear(AsientoContable asiento) {
        log.info("Creando nuevo asiento");
        
        validarTipoManual(asiento.getTipo());
        
        // Sin número, se asigna al validar el periodo, con la fecha ya definitiva (ADR-081 §3b)
        if (asiento.getNumero() != null && !asiento.getNumero().isEmpty()
                && asientoRepository.existsByNumero(asiento.getNumero())) {
            throw new IllegalArgumentException("Ya existe un asiento con el número: " + asiento.getNumero());
        }
        
        // Sin fecha implícita (mismo criterio que ADR-014): un borrador sin fecha se rechaza
        validarFechaPresente(asiento.getFecha());
        validarPeriodoAsiento(asiento.getFecha(), null, PoliticaPeriodoCerrado.RECHAZAR, asiento, null);
        
        // Estado inicial: BORRADOR
        asiento.setEstado(EstadoAsiento.BORRADOR);
        
        // Validar y establecer relación bidireccional con detalles. Un borrador puede estar
        // descuadrado o tener menos de 2 líneas (incluso ninguna): eso se valida al contabilizar.
        if (asiento.getDetalles() != null && !asiento.getDetalles().isEmpty()) {
            validarDetalles(asiento.getDetalles());
            // IMPORTANTE: Establecer la referencia del asiento en cada detalle
            asiento.getDetalles().forEach(detalle -> detalle.setAsiento(asiento));
        }
        
        AsientoContable guardado = asientoRepository.save(asiento);
        log.info("Asiento creado: {} - {}", guardado.getNumero(), guardado.getConcepto());
        
        return guardado;
    }
    
    /**
     * Un asiento creado o editado por un usuario no puede llevar un tipo automático: esos asientos los genera
     * el sistema (generarAsiento*), que no pasa por crear/actualizar.
     */
    private void validarTipoManual(TipoAsiento tipo) {
        if (tipo != null && tipo.esAutomatico()) {
            throw new IllegalArgumentException(
                "El tipo " + tipo.getNombre() + " es generado por el sistema y no se puede usar en un asiento manual");
        }
    }
    
    /**
     * Actualiza un asiento existente.
     * Solo se pueden actualizar asientos en borrador.
     * @param id ID del asiento
     * @param asientoActualizado Datos actualizados
     * @return Asiento actualizado
     */
    @Transactional
    public AsientoContable actualizar(Long id, AsientoContable asientoActualizado) {
        log.info("Actualizando asiento ID: {}", id);
        
        AsientoContable asiento = asientoRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Asiento no encontrado"));
        
        if (!asiento.puedeModificarse()) {
            throw new IllegalArgumentException(
                "Solo se pueden modificar asientos en estado BORRADOR. Estado actual: " + asiento.getEstado()
            );
        }
        
        validarFechaPresente(asientoActualizado.getFecha());
        validarPeriodoAsiento(asiento.getFecha(), null, PoliticaPeriodoCerrado.RECHAZAR, null, null);
        // ADR-081 §3c: un borrador cuya fecha cambia de año toma número de la secuencia del año nuevo
        boolean cambiaAnio = asiento.getFecha() == null
            || asiento.getFecha().getYear() != asientoActualizado.getFecha().getYear();
        validarPeriodoAsiento(asientoActualizado.getFecha(), null, PoliticaPeriodoCerrado.RECHAZAR, asiento, null);
        if (cambiaAnio) {
            asiento.setNumero(numeracion.asiento(asiento.getFecha()));
        }
        validarTipoManual(asientoActualizado.getTipo());
        
        // Actualizar campos
        asiento.setFecha(asientoActualizado.getFecha());
        asiento.setConcepto(asientoActualizado.getConcepto());
        asiento.setTipo(asientoActualizado.getTipo());
        
        // Actualizar detalles
        if (asientoActualizado.getDetalles() != null) {
            validarDetalles(asientoActualizado.getDetalles());
            asiento.getDetalles().clear();
            // IMPORTANTE: Establecer la referencia del asiento en cada detalle
            asientoActualizado.getDetalles().forEach(detalle -> detalle.setAsiento(asiento));
            asiento.getDetalles().addAll(asientoActualizado.getDetalles());
        }
        
        AsientoContable guardado = asientoRepository.save(asiento);
        log.info("Asiento actualizado: {}", guardado.getNumero());
        
        return guardado;
    }
    
    /**
     * Agrega un detalle a un asiento en borrador.
     * @param asientoId ID del asiento
     * @param detalle Detalle a agregar
     * @return Asiento actualizado
     */
    @Transactional
    public AsientoContable agregarDetalle(Long asientoId, DetalleAsiento detalle) {
        log.info("Agregando detalle a asiento ID: {}", asientoId);
        
        AsientoContable asiento = asientoRepository.findById(asientoId)
            .orElseThrow(() -> new IllegalArgumentException("Asiento no encontrado"));
        
        if (!asiento.puedeModificarse()) {
            throw new IllegalArgumentException("No se pueden agregar detalles a un asiento " + asiento.getEstado());
        }
        validarPeriodoAsiento(asiento.getFecha(), null, PoliticaPeriodoCerrado.RECHAZAR, asiento, null);
        
        // Validar cuenta
        CuentaContable cuenta = cuentaRepository.findById(detalle.getCuenta().getIdCuenta())
            .orElseThrow(() -> new IllegalArgumentException("Cuenta no encontrada"));
        
        if (!cuenta.puedeRecibirMovimientos()) {
            throw new IllegalArgumentException(
                "La cuenta " + cuenta.getCodigo() + " no acepta movimientos directos"
            );
        }
        
        detalle.setAsiento(asiento);
        asiento.getDetalles().add(detalle);
        
        return asientoRepository.save(asiento);
    }
    
    /**
     * Contabiliza un asiento (lo pone en estado CONTABILIZADO).
     * Valida que esté cuadrado antes de contabilizar.
     * @param id ID del asiento
     * @return Asiento contabilizado
     */
    @Transactional
    public AsientoContable contabilizar(Long id) {
        log.info("Contabilizando asiento ID: {}", id);
        
        AsientoContable asiento = asientoRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Asiento no encontrado"));
        
        if (asiento.getEstado() != EstadoAsiento.BORRADOR) {
            throw new IllegalArgumentException(
                "El asiento no puede contabilizarse. Estado actual: " + asiento.getEstado()
            );
        }
        
        validarFechaPresente(asiento.getFecha());
        validarPeriodoAsiento(asiento.getFecha(), null, PoliticaPeriodoCerrado.RECHAZAR, asiento, null);
        
        // Validar que tenga al menos 2 detalles
        if (asiento.getDetalles() == null || asiento.getDetalles().size() < 2) {
            throw new IllegalArgumentException("El asiento debe tener al menos 2 movimientos");
        }
        
        // Validar que esté cuadrado
        if (!asiento.estaCuadrado()) {
            throw new IllegalArgumentException(
                String.format("El asiento no está cuadrado. Debe: %s, Haber: %s",
                    asiento.getTotalDebe(), asiento.getTotalHaber())
            );
        }
        
        // Las cuentas pudieron dejar de ser hojas activas entre el guardado y la contabilización
        validarDetalles(asiento.getDetalles());
        
        asiento.contabilizar();
        
        AsientoContable guardado = asientoRepository.save(asiento);
        log.info("Asiento contabilizado: {}", guardado.getNumero());
        
        return guardado;
    }
    
    /**
     * Revierte un asiento contabilizado desde Contabilidad (ADR-023): genera su reversión con
     * {@link #generarAsientoReversion(AsientoContable, String)} (espejo fechado hoy, contabilizado y
     * enlazado) y deja el original CONTABILIZADO. Un asiento contabilizado nunca pasa a ANULADO.
     *
     * Solo se revierten asientos de tipo no automático y sin documento de origen vinculado; los demás
     * se revierten anulando su documento (factura, pago, CxP, pago a proveedor o planilla).
     *
     * @param id     ID del asiento a revertir
     * @param motivo motivo de la reversión (obligatorio)
     * @return el asiento de reversión
     * @throws IllegalArgumentException si falta el motivo o el asiento no existe
     * @throws IllegalStateException    si el asiento no es reversible desde Contabilidad, es una
     *                                  reversión o ya fue revertido
     */
    @Transactional
    public AsientoContable revertirManual(Long id, String motivo) {
        return revertirManual(id, motivo, null);
    }

    @Transactional
    public AsientoContable revertirManual(Long id, String motivo, LocalDate fechaReversion) {
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("El motivo de la reversión es obligatorio");
        }
        AsientoContable asiento = asientoRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Asiento no encontrado"));
        String motivoRechazo = asiento.motivoNoReversibleDesdeContabilidad();
        if (motivoRechazo != null) {
            throw new IllegalStateException(motivoRechazo);
        }
        LocalDate fechaEfectiva = fechaReversion != null ? fechaReversion : LocalDate.now(clock);
        if (fechaEfectiva.isBefore(asiento.getFecha())) {
            throw new IllegalArgumentException("La fecha de reversión no puede ser anterior a la fecha del asiento original ("
                + asiento.getFecha() + ")");
        }
        log.info("Revirtiendo asiento {} desde Contabilidad con fecha {}", asiento.getNumero(), fechaEfectiva);
        return generarAsientoReversion(asiento, motivo.trim(), fechaEfectiva, null);
    }

    /**
     * Asiento de reversión de otro asiento, si fue revertido.
     * @param idAsiento ID del asiento original
     * @return la reversión, si existe
     */
    public Optional<AsientoContable> obtenerReversionDe(Long idAsiento) {
        return asientoRepository.findFirstByAsientoRevertidoIdAsiento(idAsiento);
    }
    
    /**
     * Elimina un asiento en borrador.
     * @param id ID del asiento
     */
    @Transactional
    public void eliminar(Long id) {
        log.info("Eliminando asiento ID: {}", id);
        
        AsientoContable asiento = asientoRepository.findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Asiento no encontrado"));
        
        if (asiento.getEstado() != EstadoAsiento.BORRADOR) {
            throw new IllegalArgumentException(
                "Solo se pueden eliminar asientos en borrador. Estado actual: " + asiento.getEstado()
            );
        }
        validarPeriodoAsiento(asiento.getFecha(), null, PoliticaPeriodoCerrado.RECHAZAR, asiento, null);
        
        asientoRepository.delete(asiento);
        log.info("Asiento eliminado: {}", asiento.getNumero());
    }
    
    // ==================== VENTAS Y COBROS (ADR-008) ====================

    /** Clave de la cuenta de cuentas por cobrar a clientes (DR en venta, CR en cobro). */
    public static final String CLAVE_VENTA_CXC_CLIENTES = "VENTA_CXC_CLIENTES";
    /** Clave de la cuenta de ingresos por ventas (CR en venta). */
    public static final String CLAVE_VENTA_INGRESOS = "VENTA_INGRESOS";
    /** Clave de la cuenta de IVA por pagar (CR en venta). */
    public static final String CLAVE_VENTA_IVA_POR_PAGAR = "VENTA_IVA_POR_PAGAR";
    /** Clave de la cuenta de devoluciones sobre ventas: débito por la base de la nota código 06 (ADR-054, 4.1.02.001). */
    public static final String CLAVE_NOTA_CREDITO_DEVOLUCIONES = "NOTA_CREDITO_DEVOLUCIONES";
    /**
     * Clave de la cuenta de anulaciones, descuentos y rebajas sobre ventas: débito por la base de las notas códigos 01
     * y 02 (ADR-054, 4.1.02.002).
     */
    public static final String CLAVE_NOTA_CREDITO_ANULACIONES_DESCUENTOS = "NOTA_CREDITO_ANULACIONES_DESCUENTOS";
    /** Prefijo de las claves de «Saldos a favor de clientes» por moneda (ADR-054): SALDO_FAVOR_CLIENTES_&lt;CRC|USD&gt;. */
    public static final String PREFIJO_SALDO_FAVOR_CLIENTES = "SALDO_FAVOR_CLIENTES_";
    /** Clave de «Saldos a favor de clientes – CRC» (2.1.05.001). */
    public static final String CLAVE_SALDO_FAVOR_CLIENTES_CRC = PREFIJO_SALDO_FAVOR_CLIENTES + "CRC";
    /** Clave de «Saldos a favor de clientes – USD» (2.1.05.002). */
    public static final String CLAVE_SALDO_FAVOR_CLIENTES_USD = PREFIJO_SALDO_FAVOR_CLIENTES + "USD";
    /** Clave de la cuenta de anticipos de clientes (CR en cobro sin factura). */
    public static final String CLAVE_COBRO_ANTICIPOS_CLIENTES = "COBRO_ANTICIPOS_CLIENTES";
    /** Prefijo de las claves de caja/banco por método de pago: COBRO_CAJA_&lt;MetodoPago&gt;. */
    public static final String PREFIJO_COBRO_CAJA = "COBRO_CAJA_";

    /** Clave de la cuenta de ingreso por diferencial cambiario realizado (ADR-011). */
    public static final String CLAVE_DIFERENCIAL_CAMBIARIO_INGRESO = "DIFERENCIAL_CAMBIARIO_INGRESO";
    /** Clave de la cuenta de gasto por diferencial cambiario realizado (ADR-011). */
    public static final String CLAVE_DIFERENCIAL_CAMBIARIO_GASTO = "DIFERENCIAL_CAMBIARIO_GASTO";

    /** Tolerancia de redondeo (en CRC) que se ajusta en la línea de ingresos. */
    private static final BigDecimal TOLERANCIA_REDONDEO = new BigDecimal("0.02");

    /**
     * Genera y contabiliza el asiento de venta de una factura (ADR-008, regla 2).
     *
     * Estructura (montos en CRC, ADR-004):
     *   DR VENTA_CXC_CLIENTES  — total
     *   CR VENTA_INGRESOS      — subtotal (absorbe el ajuste de redondeo)
     *   CR VENTA_IVA_POR_PAGAR — impuesto (solo si &gt; 0)
     *
     * Si la factura no está en CRC, cada línea se multiplica por factura.tipoCambio
     * (HALF_UP, 2 decimales).
     *
     * Fecha (ADR-014): la de emisión de la factura, nunca la del sistema.
     *
     * @param factura Factura origen (ya persistida)
     * @return Asiento contabilizado, o null si la factura tiene total cero
     * @throws IllegalStateException si la factura no tiene fecha de emisión, falta una clave contable,
     *                               el tipo de cambio es inválido o el asiento no cuadra
     */
    @Transactional
    public AsientoContable generarAsientoVenta(Factura factura) {
        if (factura == null || factura.getIdFactura() == null) {
            throw new IllegalArgumentException("La factura debe estar persistida para generar su asiento de venta");
        }
        log.info("Generando asiento automático para factura: {}", factura.getNumeroFactura());

        // Verificar que no exista ya un asiento vigente para esta factura
        if (asientoRepository.existeAsientoVentaParaFactura(factura.getIdFactura().longValue())) {
            throw new IllegalArgumentException("Ya existe un asiento contable para esta factura");
        }

        AsientoContable asiento = construirAsientoVenta(factura);
        if (asiento == null) {
            log.warn("Factura {} con total cero — no se genera asiento de venta", factura.getNumeroFactura());
            return null;
        }
        boolean sustituta = factura.getFacturaSustituida() != null;
        validarPeriodoAsiento(asiento.getFecha(), sustituta ? factura.getFechaEmision() : null,
            sustituta ? PoliticaPeriodoCerrado.CORRER_A_PRIMER_ABIERTO : PoliticaPeriodoCerrado.RECHAZAR,
            asiento, sustituta ? "Factura sustituta " + factura.getNumeroFactura() : null);

        validarCuadre(asiento, "venta");

        AsientoContable guardado = asientoRepository.save(asiento);
        guardado.contabilizar();
        guardado = asientoRepository.save(guardado);

        log.info("Asiento de venta generado y contabilizado: {}", guardado.getNumero());
        return guardado;
    }

    /**
     * Asiento de una nota de crédito aceptada, total o parcial (ADR-051 §5, ADR-052, ADR-054). Reemplaza la reversión
     * espejo del asiento de venta (que se conserva solo para las notas ya registradas).
     *
     * Estructura (montos en CRC al tipo de cambio de la factura, el mismo del asiento de venta, ADR-011):
     *   DR cuenta de la base (único punto de decisión: {@link #resolverCuentaBaseNota}) — base de la nota
     *   DR VENTA_IVA_POR_PAGAR (solo si el impuesto &gt; 0)                               — impuesto de la nota
     *   CR VENTA_CXC_CLIENTES                                                             — total de la nota
     * El residuo de redondeo (como máximo un céntimo) se lleva a la línea de la base.
     *
     * El asiento queda enlazado a la nota y a la factura; su tipo es AUTOMATICO_NOTA_CREDITO (V47), por lo que las consultas
     * de venta vigente (tipo AUTOMATICO_VENTA) no lo cuentan.
     *
     * @param ventaOriginal asiento de venta vigente de la factura (de él sale la cuenta de ventas para 13 y 14)
     * @param fecha         fecha contable de la nota (ADR-050)
     * @throws IllegalStateException falta un parámetro contable (el mensaje lo nombra), código sin cuenta definida o
     *                               el asiento no cuadra
     */
    @Transactional
    public AsientoContable generarAsientoNotaCredito(NotaFactura nota, AsientoContable ventaOriginal, LocalDate fecha) {
        return generarAsientoNotaCredito(nota, ventaOriginal, fecha, nota != null ? nota.getTotal() : null,
            BigDecimal.ZERO);
    }

    /**
     * Igual que {@link #generarAsientoNotaCredito(NotaFactura, AsientoContable, LocalDate)} con el reparto del total de
     * la nota (T-048, ADR-053): el crédito a cuentas por cobrar es {@code creditoCxc} y el {@code excedente} se acredita
     * a «Saldos a favor de clientes» de la moneda de la factura (parámetro SALDO_FAVOR_CLIENTES_&lt;moneda&gt;). Ambos en la
     * moneda de la factura y convertidos con su tipo de cambio; el excedente en CRC es el total en CRC menos el crédito a
     * CxC en CRC, así el asiento cuadra al céntimo.
     *
     * @param creditoCxc monto acreditado a cuentas por cobrar ({@code min(total, saldo pendiente)})
     * @param excedente  total de la nota menos {@code creditoCxc}; si es mayor que 0 se exige el parámetro de saldos a favor
     */
    @Transactional
    public AsientoContable generarAsientoNotaCredito(NotaFactura nota, AsientoContable ventaOriginal, LocalDate fecha,
                                                     BigDecimal creditoCxc, BigDecimal excedente) {
        if (nota == null || nota.getFactura() == null) {
            throw new IllegalArgumentException("La nota y su factura son obligatorias para generar el asiento");
        }
        if (fecha == null) {
            throw new IllegalArgumentException("La fecha contable de la nota es obligatoria");
        }
        Factura factura = nota.getFactura();
        BigDecimal tipoCambio = resolverTipoCambio(factura);

        CuentaContable cuentaBase = resolverCuentaBaseNota(nota.getCodigoReferencia(), ventaOriginal);
        CuentaContable cuentaCxC = resolverCuenta(CLAVE_VENTA_CXC_CLIENTES);

        BigDecimal totalCrc = convertirACrc(nota.getTotal(), tipoCambio);
        BigDecimal impuestoCrc = convertirACrc(nota.getImpuesto(), tipoCambio);
        BigDecimal baseCrc = convertirACrc(nota.getSubtotal(), tipoCambio);
        BigDecimal diferencia = totalCrc.subtract(baseCrc).subtract(impuestoCrc);
        if (diferencia.signum() != 0 && diferencia.abs().compareTo(TOLERANCIA_REDONDEO) <= 0) {
            baseCrc = baseCrc.add(diferencia);
        }
        String nombreCliente = nombreCliente(factura.getCliente());

        AsientoContable asiento = new AsientoContable();
        LocalDate fechaDocNota = nota.getFechaEmision() != null ? nota.getFechaEmision().toLocalDate() : fecha;
        validarPeriodoAsiento(fecha, fechaDocNota, PoliticaPeriodoCerrado.CORRER_A_PRIMER_ABIERTO,
            asiento, "Nota de crédito " + nota.getId());
        asiento.setConcepto(truncar("Nota de crédito " + nota.getId() + " (código " + nota.getCodigoReferencia()
            + ") sobre factura " + factura.getNumeroFactura() + nombreCliente, 500));
        asiento.setTipo(TipoAsiento.AUTOMATICO_NOTA_CREDITO);
        asiento.setEstado(EstadoAsiento.BORRADOR);
        asiento.setFactura(factura);
        asiento.setNotaFactura(nota);

        List<DetalleAsiento> detalles = new ArrayList<>();
        if (baseCrc.signum() > 0) {
            DetalleAsiento debitoBase = new DetalleAsiento();
            debitoBase.setCuenta(cuentaBase);
            debitoBase.setDebe(baseCrc);
            debitoBase.setDescripcion("Base de la nota de crédito " + nota.getCodigoReferencia());
            debitoBase.setAsiento(asiento);
            detalles.add(debitoBase);
        }
        if (impuestoCrc.signum() > 0) {
            DetalleAsiento debitoIva = new DetalleAsiento();
            debitoIva.setCuenta(resolverCuenta(CLAVE_VENTA_IVA_POR_PAGAR));
            debitoIva.setDebe(impuestoCrc);
            debitoIva.setDescripcion("IVA por pagar");
            debitoIva.setAsiento(asiento);
            detalles.add(debitoIva);
        }
        BigDecimal creditoCxcCrc = convertirACrc(creditoCxc, tipoCambio);
        BigDecimal excedenteCrc = totalCrc.subtract(creditoCxcCrc);
        if (valorONulo(excedente).signum() <= 0) {
            creditoCxcCrc = totalCrc;
            excedenteCrc = BigDecimal.ZERO;
        }
        if (creditoCxcCrc.signum() > 0) {
            DetalleAsiento creditoCxC = new DetalleAsiento();
            creditoCxC.setCuenta(cuentaCxC);
            creditoCxC.setHaber(creditoCxcCrc);
            creditoCxC.setDescripcion("Cuentas por cobrar" + nombreCliente);
            creditoCxC.setAsiento(asiento);
            detalles.add(creditoCxC);
        }
        if (excedenteCrc.signum() > 0) {
            DetalleAsiento creditoSaldoFavor = new DetalleAsiento();
            creditoSaldoFavor.setCuenta(resolverCuenta(claveSaldoFavor(factura)));
            creditoSaldoFavor.setHaber(excedenteCrc);
            creditoSaldoFavor.setDescripcion(truncar("Saldo a favor del cliente" + nombreCliente, 500));
            creditoSaldoFavor.setAsiento(asiento);
            detalles.add(creditoSaldoFavor);
        }
        asiento.setDetalles(detalles);

        validarCuadre(asiento, "nota de crédito");
        AsientoContable guardado = asientoRepository.save(asiento);
        guardado.contabilizar();
        guardado = asientoRepository.save(guardado);
        log.info("Asiento {} de la nota de crédito {} (código {}) generado y contabilizado", guardado.getNumero(),
            nota.getId(), nota.getCodigoReferencia());
        return guardado;
    }

    /**
     * Único punto de decisión de la cuenta que recibe el débito por la base de una nota de crédito (ADR-052, ADR-054).
     * Sin rama por defecto: todo código sin cuenta definida se rechaza.
     * <ul>
     *   <li>01 y 02 → parámetro {@value #CLAVE_NOTA_CREDITO_ANULACIONES_DESCUENTOS} (4.1.02.002);</li>
     *   <li>06 → parámetro {@value #CLAVE_NOTA_CREDITO_DEVOLUCIONES} (4.1.02.001);</li>
     *   <li>13 y 14 → la cuenta de ventas del asiento de venta original;</li>
     *   <li>12 → rechazado (P-105, nota por exoneración aún no soportada); el resto de códigos → rechazado.</li>
     * </ul>
     *
     * @param ventaOriginal asiento de venta de la factura; solo se lee para 13 y 14
     * @throws IllegalStateException código rechazado, parámetro contable no configurado o cuenta no utilizable
     */
    public CuentaContable resolverCuentaBaseNota(String codigoReferencia, AsientoContable ventaOriginal) {
        CodigoReferenciaNota codigo = CodigoReferenciaNota.deCodigo(codigoReferencia)
            .orElseThrow(() -> new IllegalStateException("Código de referencia desconocido: " + codigoReferencia
                + "; no tiene cuenta contable para la base de la nota de crédito"));
        return switch (codigo) {
            case ANULA_DOCUMENTO, CORRIGE_MONTO -> resolverCuenta(CLAVE_NOTA_CREDITO_ANULACIONES_DESCUENTOS);
            case DEVOLUCION_MERCANCIA -> resolverCuenta(CLAVE_NOTA_CREDITO_DEVOLUCIONES);
            case ANULA_DOCUMENTO_ERROR_MATERIAL, CORRIGE_MONTO_ERROR_MATERIAL -> cuentaDeVentasDe(ventaOriginal);
            case CREDITO_EXONERACION_POSTERIOR -> throw new IllegalStateException(
                "Nota 12 por exoneración aún no soportada (P-105)");
            case REFERENCIA_OTRO_DOCUMENTO, SUSTITUYE_PROVISIONAL_CONTINGENCIA, SUSTITUYE_COMPROBANTE, FACTURA_ENDOSADA,
                 NOTA_CREDITO_FINANCIERA, NOTA_DEBITO_FINANCIERA, PROVEEDOR_NO_DOMICILIADO,
                 SUSTITUYE_COMPROBANTE_ERROR_MATERIAL, SUSTITUYE_COMPROBANTE_RECHAZADO, PAGO_A_COMPROBANTE, OTROS ->
                throw new IllegalStateException("El código " + codigo.getCodigo() + " (" + codigo.getNombre()
                    + ") no tiene cuenta contable definida para la base de la nota de crédito");
        };
    }

    /** Cuenta de ventas del asiento de venta original: su línea de crédito que no es el IVA por pagar. */
    private CuentaContable cuentaDeVentasDe(AsientoContable ventaOriginal) {
        if (ventaOriginal == null) {
            throw new IllegalStateException("Las notas 13 y 14 toman la cuenta de ventas del asiento de venta "
                + "original, y la factura no tiene uno vigente");
        }
        String codigoIva = parametroContableRepository.findByClave(CLAVE_VENTA_IVA_POR_PAGAR)
            .map(ParametroContable::getCuentaContable).map(CuentaContable::getCodigo).orElse(null);
        return ventaOriginal.getDetalles().stream()
            .filter(d -> d.getHaber() != null && d.getHaber().signum() > 0 && d.getCuenta() != null)
            .map(DetalleAsiento::getCuenta)
            .filter(c -> !Objects.equals(c.getCodigo(), codigoIva))
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("El asiento de venta " + ventaOriginal.getNumero()
                + " no tiene una línea de crédito a ventas"));
    }

    /**
     * Genera y contabiliza el asiento de cobro de un pago (ADR-008 regla 3, ADR-011).
     *
     * Estructura (montos en CRC):
     *   DR hoja de la cuenta bancaria de destino (TRANSFERENCIA, ADR-018) o
     *      COBRO_CAJA_&lt;MetodoPago&gt; (demás medios) — monto del pago en CRC al tipo de cambio del pago
     *   CR VENTA_CXC_CLIENTES (con factura)   — montoAplicado × factura.tipoCambio
     *   CR COBRO_ANTICIPOS_CLIENTES (adelanto) — monto del pago en CRC (sin diferencial)
     *   CR DIFERENCIAL_CAMBIARIO_INGRESO      — si caja &gt; CxC
     *   DR DIFERENCIAL_CAMBIARIO_GASTO        — si caja &lt; CxC
     *
     * Pagos anteriores a ADR-011 (sin moneda/tipoCambio/montoAplicado) se tratan como pagos en la
     * moneda de la factura al tipo de cambio de la factura (CRC para adelantos): sin diferencial.
     *
     * Fecha (ADR-014): la del pago (pago.fechaPago), nunca la del sistema.
     *
     * @param pago Pago origen en estado CONFIRMADO o CONCILIADO
     * @return Asiento contabilizado
     * @throws IllegalStateException si el pago no es válido o no tiene fecha, falta una clave contable
     *                               (incluidas DIFERENCIAL_CAMBIARIO_* cuando hay diferencia), un cobro por
     *                               TRANSFERENCIA no tiene cuenta bancaria de destino (sin respaldo, ADR-014/018)
     *                               o su hoja no es una hoja activa, o el asiento no cuadra
     */
    @Transactional
    public AsientoContable generarAsientoPago(Pago pago) {
        if (pago == null || pago.getIdPago() == null) {
            throw new IllegalArgumentException("El pago debe estar persistido para generar su asiento de cobro");
        }
        log.info("Generando asiento automático para pago ID: {}", pago.getIdPago());

        if (!pago.esValido()) {
            throw new IllegalStateException(
                "Solo se contabilizan pagos CONFIRMADOS o CONCILIADOS. Estado actual: " + pago.getEstado());
        }

        // Verificar que no exista ya un asiento vigente para este pago
        if (asientoRepository.existeAsientoPagoParaPago(pago.getIdPago())) {
            throw new IllegalArgumentException("Ya existe un asiento contable para este pago");
        }

        if (pago.getMetodoPago() == null) {
            throw new IllegalStateException("El pago " + pago.getNumeroPago() + " no tiene método de pago");
        }
        LocalDate fecha = fechaEconomica(pago.getFechaPago() != null ? pago.getFechaPago().toLocalDate() : null,
            "El pago " + pago.getNumeroPago(), "fechaPago");

        Factura factura = pago.getFactura();
        CuentaContable cuentaCaja = cuentaDebitoCobro(pago);
        CuentaContable cuentaCredito = factura != null
            ? resolverCuenta(CLAVE_VENTA_CXC_CLIENTES)
            : resolverCuenta(CLAVE_COBRO_ANTICIPOS_CLIENTES);

        // ADR-011: moneda y tipo de cambio propios del pago
        MonedaFE monedaDocumento = factura != null ? ConversionMoneda.oCrc(factura.getMonedaFE()) : null;
        MonedaFE monedaPago = pago.getMoneda() != null ? pago.getMoneda()
            : (monedaDocumento != null ? monedaDocumento : MonedaFE.CRC);
        BigDecimal tipoCambioPago = tipoCambioDelPago(pago, monedaPago, monedaDocumento, factura);
        BigDecimal montoCajaCrc = ConversionMoneda.montoEnCrc(pago.getMonto(), monedaPago, tipoCambioPago);

        BigDecimal creditoCrc;
        if (factura != null) {
            BigDecimal montoAplicado = pago.getMontoAplicado() != null
                ? pago.getMontoAplicado()
                : ConversionMoneda.montoAplicado(pago.getMonto(), monedaPago, monedaDocumento, tipoCambioPago);
            creditoCrc = convertirACrc(montoAplicado, resolverTipoCambio(factura));
        } else {
            // Adelanto sin factura: se acredita al tipo de cambio del pago, sin diferencial
            creditoCrc = montoCajaCrc;
        }

        String nombreCliente = nombreCliente(pago.getCliente() != null ? pago.getCliente()
            : (factura != null ? factura.getCliente() : null));
        String origen = factura != null ? "Factura " + factura.getNumeroFactura() : "Adelanto sin factura";

        AsientoContable asiento = new AsientoContable();
        validarPeriodoAsiento(fecha, null, PoliticaPeriodoCerrado.RECHAZAR, asiento, null);
        asiento.setConcepto(truncar("Cobro " + pago.getNumeroPago() + " - " + pago.getMetodoPago().getDescripcion()
            + " - " + origen + nombreCliente, 500));
        asiento.setTipo(TipoAsiento.AUTOMATICO_PAGO);
        asiento.setEstado(EstadoAsiento.BORRADOR);
        asiento.setPago(pago);

        List<DetalleAsiento> detalles = new ArrayList<>();

        // Débito: hoja de la cuenta bancaria de destino (TRANSFERENCIA) o caja según método de pago
        detalles.add(linea(asiento, cuentaCaja, montoCajaCrc, null,
            truncar("Recibo: " + pago.getMetodoPago().getDescripcion()
                + (pago.getCuentaBancariaDestino() != null && pago.getMetodoPago().requiereCuentaBancaria()
                    ? " — " + pago.getCuentaBancariaDestino().getEntidad() : ""), 500)));

        // Crédito: CxC clientes (con factura) o anticipos de clientes (adelanto)
        detalles.add(linea(asiento, cuentaCredito, null, creditoCrc,
            factura != null ? "Aplicado a " + origen : "Anticipo de cliente"));

        // Diferencial cambiario realizado: lo recibido en CRC vs lo que se rebaja de la CxC
        agregarDiferencialCambiario(asiento, detalles, montoCajaCrc.subtract(creditoCrc),
            "Cobro " + pago.getNumeroPago());

        asiento.setDetalles(detalles);

        validarCuadre(asiento, "cobro");

        AsientoContable guardado = asientoRepository.save(asiento);
        guardado.contabilizar();
        guardado = asientoRepository.save(guardado);

        log.info("Asiento de pago generado y contabilizado: {}", guardado.getNumero());
        return guardado;
    }

    /** Clave del parámetro de «Saldos a favor de clientes» de la moneda de la factura (sin valor por defecto, ADR-024). */
    public static String claveSaldoFavor(Factura factura) {
        return claveSaldoFavor(factura.getMonedaFE() != null ? factura.getMonedaFE().getCodigo() : "CRC");
    }

    public static String claveSaldoFavor(String codigoMoneda) {
        return PREFIJO_SALDO_FAVOR_CLIENTES + codigoMoneda;
    }

    /**
     * Genera y contabiliza el asiento de la aplicación de un saldo a favor a una factura (T-048, ADR-055, ADR-057).
     *
     * Estructura (montos en CRC, ver {@link CalculoAplicacionSaldoFavor}):
     *   DR SALDO_FAVOR_CLIENTES_&lt;moneda&gt;   — monto × TC de origen del saldo
     *   CR VENTA_CXC_CLIENTES               — monto × TC de la factura destino
     *   CR DIFERENCIAL_CAMBIARIO_INGRESO    — si el débito excede al crédito
     *   DR DIFERENCIAL_CAMBIARIO_GASTO      — si el crédito excede al débito
     *
     * El asiento es de tipo AUTOMATICO_PAGO y queda enlazado al pago NOTA_CREDITO de la aplicación: al anular ese pago,
     * {@link #revertirAsientoPago} lo revierte (una sola vez, ADR-023). Fecha: la de la aplicación.
     *
     * @throws IllegalStateException falta un parámetro contable (el mensaje lo nombra) o el asiento no cuadra
     */
    @Transactional
    public AsientoContable generarAsientoAplicacionSaldoFavor(SaldoFavorCliente saldo, Factura destino, Pago pago,
                                                              CalculoAplicacionSaldoFavor calculo, LocalDate fecha) {
        if (saldo == null || destino == null || pago == null || calculo == null || fecha == null) {
            throw new IllegalArgumentException("Saldo, factura, pago, cálculo y fecha son obligatorios");
        }
        CuentaContable cuentaSaldo = resolverCuenta(claveSaldoFavor(saldo.getMoneda()));
        CuentaContable cuentaCxc = resolverCuenta(CLAVE_VENTA_CXC_CLIENTES);
        String nombreCliente = nombreCliente(destino.getCliente());

        AsientoContable asiento = new AsientoContable();
        validarPeriodoAsiento(fecha, null, PoliticaPeriodoCerrado.RECHAZAR, asiento, null);
        asiento.setConcepto(truncar("Aplicación de saldo a favor (nota " + saldo.getNota().getId() + ") a factura "
            + destino.getNumeroFactura() + nombreCliente, 500));
        asiento.setTipo(TipoAsiento.AUTOMATICO_PAGO);
        asiento.setEstado(EstadoAsiento.BORRADOR);
        asiento.setPago(pago);

        List<DetalleAsiento> detalles = new ArrayList<>();
        detalles.add(linea(asiento, cuentaSaldo, calculo.debeSaldoCrc(), null,
            "Saldo a favor aplicado a " + destino.getNumeroFactura()));
        detalles.add(linea(asiento, cuentaCxc, null, calculo.haberCxcCrc(),
            "Aplicado a factura " + destino.getNumeroFactura()));
        agregarDiferencialCambiario(asiento, detalles, calculo.debeSaldoCrc().subtract(calculo.haberCxcCrc()),
            "Saldo a favor " + saldo.getId());
        asiento.setDetalles(detalles);

        validarCuadre(asiento, "aplicación de saldo a favor");
        AsientoContable guardado = asientoRepository.save(asiento);
        guardado.contabilizar();
        guardado = asientoRepository.save(guardado);
        log.info("Asiento {} de la aplicación del saldo a favor {} a la factura {} generado y contabilizado",
            guardado.getNumero(), saldo.getId(), destino.getNumeroFactura());
        return guardado;
    }

    /**
     * Genera y contabiliza el asiento del pago de una devolución en dinero de un saldo a favor (T-049, ADR-058 §3).
     *
     * Estructura (montos en CRC, ver {@link CalculoDevolucionSaldoFavor}):
     *   DR SALDO_FAVOR_CLIENTES_&lt;moneda&gt;   — monto × TC de origen del saldo
     *   CR hoja de la cuenta bancaria de la empresa (ADR-018) — monto × TC del día del pago
     *   CR DIFERENCIAL_CAMBIARIO_INGRESO    — si el débito excede al crédito (ganancia realizada)
     *   DR DIFERENCIAL_CAMBIARIO_GASTO      — si el crédito excede al débito (pérdida realizada)
     *
     * Tipo AUTOMATICO_DEVOLUCION_SALDO_FAVOR (V50), sin pago ni otro documento enlazado: la devolución guarda el asiento
     * (devoluciones_saldo_favor.asiento_id) y no es un cobro (ninguna consulta por AUTOMATICO_PAGO lo cuenta), así que no entra en caja ni en los pagos del día. Es el único asiento de la devolución;
     * una devolución PAGADA no se reversa en B2 (se corrige con un asiento manual documentado).
     *
     * @throws IllegalStateException falta un parámetro contable (el mensaje lo nombra), la hoja de la cuenta bancaria no
     *                               es utilizable o el asiento no cuadra
     */
    @Transactional
    public AsientoContable generarAsientoDevolucionSaldoFavor(DevolucionSaldoFavor devolucion, SaldoFavorCliente saldo,
                                                              CuentaBancaria cuentaBancaria,
                                                              CalculoDevolucionSaldoFavor calculo, LocalDate fecha) {
        if (devolucion == null || saldo == null || cuentaBancaria == null || calculo == null || fecha == null) {
            throw new IllegalArgumentException("Devolución, saldo, cuenta bancaria, cálculo y fecha son obligatorios");
        }
        CuentaContable cuentaSaldo = resolverCuenta(claveSaldoFavor(saldo.getMoneda()));
        String documento = "la devolución " + devolucion.getId() + " del saldo a favor " + saldo.getId();
        CuentaContable cuentaBanco = cuentaContableDeCuentaBancaria(cuentaBancaria, documento);

        AsientoContable asiento = new AsientoContable();
        validarPeriodoAsiento(fecha, null, PoliticaPeriodoCerrado.RECHAZAR, asiento, null);
        asiento.setConcepto(truncar("Devolución en dinero de saldo a favor (nota " + saldo.getNota().getId()
            + ") " + nombreCliente(saldo.getCliente()) + " — comprobante " + devolucion.getNumeroComprobante(), 500));
        asiento.setTipo(TipoAsiento.AUTOMATICO_DEVOLUCION_SALDO_FAVOR);
        asiento.setEstado(EstadoAsiento.BORRADOR);

        List<DetalleAsiento> detalles = new ArrayList<>();
        detalles.add(linea(asiento, cuentaSaldo, calculo.debeSaldoCrc(), null,
            "Devolución del saldo a favor " + saldo.getId()));
        detalles.add(linea(asiento, cuentaBanco, null, calculo.haberBancoCrc(),
            truncar("Devolución " + devolucion.getId() + " — " + cuentaBancaria.getEntidad() + " — comprobante "
                + devolucion.getNumeroComprobante(), 500)));
        agregarDiferencialCambiario(asiento, detalles, calculo.diferencialNeto(), "Saldo a favor " + saldo.getId());
        asiento.setDetalles(detalles);

        validarCuadre(asiento, "devolución de saldo a favor");
        AsientoContable guardado = asientoRepository.save(asiento);
        guardado.contabilizar();
        guardado = asientoRepository.save(guardado);
        log.info("Asiento {} de la devolución {} del saldo a favor {} generado y contabilizado", guardado.getNumero(),
            devolucion.getId(), saldo.getId());
        return guardado;
    }

    /**
     * Cuenta que se debita en un cobro (ADR-018): la hoja de la cuenta bancaria de destino para
     * TRANSFERENCIA; la clave COBRO_CAJA_&lt;MetodoPago&gt; para los demás medios.
     * @throws IllegalStateException si un cobro por TRANSFERENCIA no tiene cuenta bancaria (sin respaldo)
     */
    private CuentaContable cuentaDebitoCobro(Pago pago) {
        if (!pago.getMetodoPago().requiereCuentaBancaria()) {
            return resolverCuenta(PREFIJO_COBRO_CAJA + pago.getMetodoPago().name());
        }
        CuentaBancaria destino = pago.getCuentaBancariaDestino();
        if (destino == null) {
            throw new IllegalStateException("El cobro " + pago.getNumeroPago() + " por "
                + pago.getMetodoPago().getDescripcion()
                + " no tiene cuenta bancaria de destino; no se puede contabilizar sin ella (ADR-018)");
        }
        return cuentaContableDeCuentaBancaria(destino, "el cobro " + pago.getNumeroPago());
    }

    /**
     * Hoja contable de una cuenta bancaria (ADR-018), con la misma regla que {@link #resolverCuenta}:
     * activa, que acepta movimientos y sin subcuentas (ADR-017).
     * @param documento texto del documento para el mensaje (p. ej. "el cobro PAG-...")
     * @throws IllegalStateException si la cuenta bancaria no tiene hoja o la hoja no puede recibir movimientos
     */
    private CuentaContable cuentaContableDeCuentaBancaria(CuentaBancaria cuentaBancaria, String documento) {
        CuentaContable cuenta = cuentaBancaria.getCuentaContable();
        if (cuenta == null) {
            throw new IllegalStateException("La cuenta bancaria " + cuentaBancaria.getEntidad() + " de " + documento
                + " no tiene cuenta contable (ADR-018)");
        }
        String motivo = motivoNoEsHojaUtilizable(cuenta);
        if (motivo != null) {
            throw new IllegalStateException(String.format(
                "La cuenta bancaria %s de %s apunta a la cuenta %s, que %s; solo una cuenta hoja activa "
                    + "que acepta movimientos puede recibir asientos automáticos (ADR-017)",
                cuentaBancaria.getEntidad(), documento, cuenta.getCodigo(), motivo));
        }
        return cuenta;
    }

    /**
     * Tipo de cambio del pago (ADR-011). Si el pago no lo trae (pagos anteriores a ADR-011) se usa
     * el de la factura, o 1 para adelantos en CRC.
     * @throws IllegalStateException si hay moneda extranjera involucrada y no hay tipo de cambio válido
     */
    private BigDecimal tipoCambioDelPago(Pago pago, MonedaFE monedaPago, MonedaFE monedaDocumento, Factura factura) {
        MonedaFE extranjera;
        try {
            extranjera = ConversionMoneda.monedaExtranjera(monedaPago,
                monedaDocumento != null ? monedaDocumento : monedaPago);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
        if (extranjera == MonedaFE.CRC) {
            return BigDecimal.ONE;
        }
        BigDecimal tipoCambio = pago.getTipoCambio();
        if (tipoCambio == null && factura != null) {
            tipoCambio = resolverTipoCambio(factura);
        }
        if (tipoCambio == null || tipoCambio.signum() <= 0) {
            throw new IllegalStateException(String.format(
                "El pago %s involucra %s y requiere un tipo de cambio mayor a 0 para contabilizarse en CRC",
                pago.getNumeroPago(), extranjera.getCodigo()));
        }
        return tipoCambio;
    }

    /**
     * Agrega la línea de diferencial cambiario realizado (ADR-011).
     * @param ganancia &gt; 0 → CR DIFERENCIAL_CAMBIARIO_INGRESO; &lt; 0 → DR DIFERENCIAL_CAMBIARIO_GASTO; 0 → nada
     * @throws IllegalStateException si la clave contable requerida no está configurada
     */
    private void agregarDiferencialCambiario(AsientoContable asiento, List<DetalleAsiento> detalles,
                                             BigDecimal ganancia, String referencia) {
        if (ganancia.signum() > 0) {
            detalles.add(linea(asiento, resolverCuenta(CLAVE_DIFERENCIAL_CAMBIARIO_INGRESO), null, ganancia,
                "Diferencial cambiario (ingreso) — " + referencia));
        } else if (ganancia.signum() < 0) {
            detalles.add(linea(asiento, resolverCuenta(CLAVE_DIFERENCIAL_CAMBIARIO_GASTO), ganancia.negate(), null,
                "Diferencial cambiario (gasto) — " + referencia));
        }
    }

    private static DetalleAsiento linea(AsientoContable asiento, CuentaContable cuenta,
                                        BigDecimal debe, BigDecimal haber, String descripcion) {
        DetalleAsiento detalle = new DetalleAsiento();
        detalle.setCuenta(cuenta);
        if (debe != null) {
            detalle.setDebe(debe);
        }
        if (haber != null) {
            detalle.setHaber(haber);
        }
        detalle.setDescripcion(truncar(descripcion, 500));
        detalle.setAsiento(asiento);
        return detalle;
    }

    /**
     * Genera y contabiliza el asiento de reversión de un asiento contabilizado (ADR-008, regla 4).
     * Crea líneas espejo (debe ↔ haber) con el mismo tipo y los mismos vínculos de origen,
     * y referencia el asiento original en {@code asientoRevertido} y en el concepto.
     * El asiento original no se edita ni se borra.
     *
     * @param original Asiento contabilizado a revertir
     * @param motivo   Motivo de la reversión
     * @return Asiento de reversión contabilizado
     * @throws IllegalStateException si el original no es reversible o la reversión no cuadra
     */
    @Transactional
    public AsientoContable generarAsientoReversion(AsientoContable original, String motivo) {
        return generarAsientoReversion(original, motivo, LocalDate.now(clock), null);
    }

    /**
     * Igual que {@link #generarAsientoReversion(AsientoContable, String)}, con la fecha indicada y, si la reversión
     * la origina una nota de crédito aceptada, ligada a esa nota además de a la factura (ADR-037 §4).
     *
     * @param fecha fecha del asiento de reversión
     * @param nota  nota que origina la reversión, o null
     */
    @Transactional
    public AsientoContable generarAsientoReversion(AsientoContable original, String motivo, LocalDate fecha,
                                                   NotaFactura nota) {
        if (fecha == null) {
            throw new IllegalArgumentException("La fecha de la reversión es obligatoria");
        }
        if (original == null) {
            throw new IllegalArgumentException("El asiento a revertir es obligatorio");
        }
        if (original.getEstado() != EstadoAsiento.CONTABILIZADO) {
            throw new IllegalStateException(
                "Solo se revierten asientos contabilizados. Estado actual: " + original.getEstado());
        }
        if (original.getAsientoRevertido() != null) {
            throw new IllegalStateException("El asiento " + original.getNumero() + " es una reversión y no puede revertirse");
        }
        if (original.getIdAsiento() != null
                && asientoRepository.existsByAsientoRevertidoIdAsiento(original.getIdAsiento())) {
            throw new IllegalStateException("El asiento " + original.getNumero() + " ya fue revertido");
        }

        log.info("Generando reversión del asiento {}", original.getNumero());

        AsientoContable reversion = new AsientoContable();
        validarPeriodoAsiento(fecha, null, PoliticaPeriodoCerrado.RECHAZAR, reversion, null);
        String sufijoMotivo = (motivo != null && !motivo.isBlank()) ? " - " + motivo.trim() : "";
        reversion.setConcepto(truncar("Reversión del asiento " + original.getNumero() + sufijoMotivo, 500));
        reversion.setTipo(original.getTipo());
        reversion.setEstado(EstadoAsiento.BORRADOR);
        reversion.setFactura(original.getFactura());
        reversion.setPago(original.getPago());
        reversion.setCuentaPorPagar(original.getCuentaPorPagar());
        reversion.setPagoProveedor(original.getPagoProveedor());
        reversion.setNomina(original.getNomina());
        reversion.setAsientoRevertido(original);
        reversion.setNotaFactura(nota);

        List<DetalleAsiento> detalles = new ArrayList<>();
        for (DetalleAsiento linea : original.getDetalles()) {
            DetalleAsiento espejo = new DetalleAsiento();
            espejo.setCuenta(linea.getCuenta());
            // Líneas espejo: el debe original pasa al haber y viceversa
            espejo.setDebe(linea.getHaber());
            espejo.setHaber(linea.getDebe());
            espejo.setDescripcion(truncar("Reversión: " + (linea.getDescripcion() != null ? linea.getDescripcion() : ""), 500));
            espejo.setAsiento(reversion);
            detalles.add(espejo);
        }
        reversion.setDetalles(detalles);

        validarCuadre(reversion, "reversión");

        AsientoContable guardado = asientoRepository.save(reversion);
        guardado.contabilizar();
        guardado = asientoRepository.save(guardado);

        log.info("Asiento de reversión {} generado para {}", guardado.getNumero(), original.getNumero());
        return guardado;
    }

    /**
     * Revierte los asientos de venta vigentes de una factura.
     * @param factura Factura origen
     * @param motivo  Motivo de la reversión
     * @return Asientos de reversión generados (vacío si no había asiento vigente)
     */
    /**
     * Asientos de venta vigentes (contabilizados y sin revertir) de la factura.
     */
    @Transactional(readOnly = true)
    public List<AsientoContable> obtenerAsientosVentaVigentes(Factura factura) {
        return asientoRepository.findAsientosVentaVigentes(factura.getIdFactura().longValue());
    }

    @Transactional
    public List<AsientoContable> revertirAsientoVenta(Factura factura, String motivo) {
        List<AsientoContable> reversiones = new ArrayList<>();
        for (AsientoContable vigente : asientoRepository.findAsientosVentaVigentes(factura.getIdFactura().longValue())) {
            reversiones.add(generarAsientoReversion(vigente, motivo));
        }
        return reversiones;
    }

    /**
     * Revierte los asientos de cobro vigentes de un pago.
     * @param pago   Pago origen
     * @param motivo Motivo de la reversión
     * @return Asientos de reversión generados (vacío si el pago no estaba contabilizado)
     */
    @Transactional
    public List<AsientoContable> revertirAsientoPago(Pago pago, String motivo) {
        List<AsientoContable> reversiones = new ArrayList<>();
        for (AsientoContable vigente : asientoRepository.findAsientosPagoVigentes(pago.getIdPago())) {
            reversiones.add(generarAsientoReversion(vigente, motivo));
        }
        return reversiones;
    }

    /**
     * Indica si el pago ya tiene un asiento de cobro vigente.
     * @param pago Pago a verificar
     * @return true si existe un asiento de cobro vigente
     */
    public boolean tieneAsientoPagoVigente(Pago pago) {
        return pago.getIdPago() != null && asientoRepository.existeAsientoPagoParaPago(pago.getIdPago());
    }

    /**
     * Indica si la factura tiene algún asiento contabilizado vinculado.
     * @param facturaId ID de la factura
     * @return true si existe al menos un asiento contabilizado
     */
    public boolean tieneAsientoContabilizadoFactura(Integer facturaId) {
        return facturaId != null && asientoRepository.existeAsientoContabilizadoParaFactura(facturaId.longValue());
    }

    /**
     * Indica si el pago tiene algún asiento contabilizado vinculado.
     * @param pagoId ID del pago
     * @return true si existe al menos un asiento contabilizado
     */
    public boolean tieneAsientoContabilizadoPago(Long pagoId) {
        return pagoId != null && asientoRepository.existeAsientoContabilizadoParaPago(pagoId);
    }

    /**
     * Sincroniza el asiento de venta tras editar una factura ya contabilizada.
     * Si los montos en CRC (subtotal, impuesto, total, moneda o tipo de cambio) cambiaron
     * respecto del asiento vigente, revierte el asiento vigente y genera uno nuevo.
     * Las facturas sin asiento vigente (históricas) no se contabilizan aquí.
     *
     * @param factura Factura editada
     * @return El nuevo asiento de venta, o null si no hubo cambios o no había asiento
     */
    @Transactional
    public AsientoContable sincronizarAsientoVenta(Factura factura) {
        if (factura == null || factura.getIdFactura() == null) {
            return null;
        }
        List<AsientoContable> vigentes = asientoRepository.findAsientosVentaVigentes(factura.getIdFactura().longValue());
        if (vigentes.isEmpty()) {
            return null;
        }

        AsientoContable esperado = construirAsientoVenta(factura);
        boolean sinCambios = vigentes.size() == 1 && esperado != null
            && resumenPorCuenta(vigentes.get(0)).equals(resumenPorCuenta(esperado));
        if (sinCambios) {
            return null;
        }

        log.info("Montos de la factura {} cambiaron — se revierte y regenera el asiento de venta",
            factura.getNumeroFactura());
        for (AsientoContable vigente : vigentes) {
            generarAsientoReversion(vigente, "Modificación de montos de la factura " + factura.getNumeroFactura(),
                vigente.getFecha(), null);
        }
        return generarAsientoVenta(factura);
    }

    /**
     * Contabiliza el asiento de venta tras guardar las líneas de una factura.
     *
     * El flujo de creación guarda primero la factura sin líneas (total cero, sin asiento)
     * y luego sus líneas. Si la factura no tenía líneas antes de este guardado
     * ({@code primeraCargaDeLineas}) y no tiene asiento de venta vigente, se genera aquí.
     * En cualquier otro caso se delega en {@link #sincronizarAsientoVenta(Factura)}, de modo
     * que las facturas históricas (con líneas y sin asiento) siguen sin contabilizarse.
     *
     * @param factura              Factura con totales ya actualizados
     * @param primeraCargaDeLineas true si la factura no tenía líneas antes del guardado
     * @return El asiento generado, o null si no hubo nada que contabilizar
     */
    @Transactional
    public AsientoContable contabilizarVentaTrasGuardarLineas(Factura factura, boolean primeraCargaDeLineas) {
        if (factura == null || factura.getIdFactura() == null) {
            return null;
        }
        if (primeraCargaDeLineas
                && !asientoRepository.existeAsientoVentaParaFactura(factura.getIdFactura().longValue())) {
            return generarAsientoVenta(factura);
        }
        return sincronizarAsientoVenta(factura);
    }

    /**
     * Fecha del asiento de venta (ADR-014, ADR-050 §1): la fecha de emisión de la factura, también en la sustituta 15
     * (cambia ADR-045 §4). La sustituta usa su fecha contable guardada al crearla, que es esa misma fecha y el único
     * punto que P-018 reemplazará por el primer período abierto. El mes del IVA va aparte
     * ({@code periodoFiscalAtribucion}).
     */
    private LocalDate fechaContableDeVenta(Factura factura) {
        if (factura.getFacturaSustituida() != null) {
            if (factura.getFechaContable() == null) {
                throw new IllegalStateException("La factura sustituta " + factura.getNumeroFactura()
                    + " no tiene fecha contable");
            }
            return factura.getFechaContable();
        }
        return factura.getFechaEmision();
    }

    /**
     * Construye (sin persistir ni numerar) el asiento de venta de una factura, con montos en CRC.
     * @return Asiento en borrador, o null si el total es cero
     */
    private AsientoContable construirAsientoVenta(Factura factura) {
        BigDecimal tipoCambio = resolverTipoCambio(factura);

        BigDecimal total = valorONulo(factura.getTotal());
        if (total.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        LocalDate fecha = fechaEconomica(fechaContableDeVenta(factura),
            "La factura " + factura.getNumeroFactura(), "fechaEmision");
        BigDecimal subtotal = valorONulo(factura.getSubtotal());
        BigDecimal impuesto = valorONulo(factura.getImpuesto());

        BigDecimal totalCrc = convertirACrc(total, tipoCambio);
        BigDecimal impuestoCrc = convertirACrc(impuesto, tipoCambio);
        BigDecimal ingresosCrc = convertirACrc(subtotal, tipoCambio);

        // Ajuste del centavo: la diferencia de redondeo se lleva a la línea de ingresos
        BigDecimal diferencia = totalCrc.subtract(ingresosCrc).subtract(impuestoCrc);
        if (diferencia.signum() != 0 && diferencia.abs().compareTo(TOLERANCIA_REDONDEO) <= 0) {
            ingresosCrc = ingresosCrc.add(diferencia);
        }

        CuentaContable cuentaCxC = resolverCuenta(CLAVE_VENTA_CXC_CLIENTES);
        CuentaContable cuentaIngresos = resolverCuenta(CLAVE_VENTA_INGRESOS);

        String nombreCliente = nombreCliente(factura.getCliente());

        AsientoContable asiento = new AsientoContable();
        asiento.setFecha(fecha);
        asiento.setConcepto(truncar("Venta según factura " + factura.getNumeroFactura() + nombreCliente, 500));
        asiento.setTipo(TipoAsiento.AUTOMATICO_VENTA);
        asiento.setEstado(EstadoAsiento.BORRADOR);
        asiento.setFactura(factura);

        List<DetalleAsiento> detalles = new ArrayList<>();

        // Débito: Cuentas por Cobrar (Total factura)
        DetalleAsiento debitoCxC = new DetalleAsiento();
        debitoCxC.setCuenta(cuentaCxC);
        debitoCxC.setDebe(totalCrc);
        debitoCxC.setDescripcion("Cuentas por cobrar" + nombreCliente);
        debitoCxC.setAsiento(asiento);
        detalles.add(debitoCxC);

        // Crédito: Ingresos por ventas (Subtotal + ajuste de redondeo)
        if (ingresosCrc.compareTo(BigDecimal.ZERO) > 0) {
            DetalleAsiento creditoVentas = new DetalleAsiento();
            creditoVentas.setCuenta(cuentaIngresos);
            creditoVentas.setHaber(ingresosCrc);
            creditoVentas.setDescripcion("Venta de mercadería");
            creditoVentas.setAsiento(asiento);
            detalles.add(creditoVentas);
        }

        // Crédito: IVA por Pagar (Impuesto)
        if (impuestoCrc.compareTo(BigDecimal.ZERO) > 0) {
            CuentaContable cuentaIva = resolverCuenta(CLAVE_VENTA_IVA_POR_PAGAR);
            DetalleAsiento creditoIva = new DetalleAsiento();
            creditoIva.setCuenta(cuentaIva);
            creditoIva.setHaber(impuestoCrc);
            creditoIva.setDescripcion("IVA por pagar");
            creditoIva.setAsiento(asiento);
            detalles.add(creditoIva);
        }

        asiento.setDetalles(detalles);
        return asiento;
    }

    /**
     * Determina el tipo de cambio a CRC de una factura (ADR-004).
     * @return 1 para CRC; factura.tipoCambio en otro caso
     * @throws IllegalStateException si la moneda no es CRC y el tipo de cambio es nulo o &lt;= 0
     */
    private BigDecimal resolverTipoCambio(Factura factura) {
        if (factura.getMonedaFE() == null || factura.getMonedaFE() == MonedaFE.CRC) {
            return BigDecimal.ONE;
        }
        BigDecimal tipoCambio = factura.getTipoCambio();
        if (tipoCambio == null || tipoCambio.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException(String.format(
                "La factura %s está en %s y requiere un tipo de cambio mayor a 0 para contabilizarse en CRC",
                factura.getNumeroFactura(), factura.getMonedaFE().getCodigo()));
        }
        return tipoCambio;
    }

    private static BigDecimal convertirACrc(BigDecimal monto, BigDecimal tipoCambio) {
        return valorONulo(monto).multiply(tipoCambio).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal valorONulo(BigDecimal valor) {
        return valor != null ? valor : BigDecimal.ZERO;
    }

    private static String nombreCliente(Cliente cliente) {
        return cliente != null && cliente.getNombre() != null ? " - " + cliente.getNombre() : "";
    }

    private static String truncar(String texto, int max) {
        return texto.length() > max ? texto.substring(0, max) : texto;
    }

    /**
     * Valida que el asiento cuadre antes de guardarlo (ADR-008, regla 6).
     * @throws IllegalStateException si total debe != total haber
     */
    private static void validarCuadre(AsientoContable asiento, String origen) {
        if (!asiento.estaCuadrado()) {
            throw new IllegalStateException(String.format(
                "El asiento de %s no cuadra — debe: %s, haber: %s",
                origen, asiento.getTotalDebe(), asiento.getTotalHaber()));
        }
    }

    /**
     * Resume un asiento como mapa (cuenta|lado → monto) para comparar asientos sin importar el orden.
     */
    private static Map<String, BigDecimal> resumenPorCuenta(AsientoContable asiento) {
        Map<String, BigDecimal> resumen = new HashMap<>();
        for (DetalleAsiento d : asiento.getDetalles()) {
            CuentaContable c = d.getCuenta();
            String cuenta = c == null ? "?" : (c.getIdCuenta() != null ? "id:" + c.getIdCuenta() : "cod:" + c.getCodigo());
            if (d.getDebe() != null && d.getDebe().signum() > 0) {
                resumen.merge(cuenta + "|D", d.getDebe().setScale(2, RoundingMode.HALF_UP), BigDecimal::add);
            }
            if (d.getHaber() != null && d.getHaber().signum() > 0) {
                resumen.merge(cuenta + "|H", d.getHaber().setScale(2, RoundingMode.HALF_UP), BigDecimal::add);
            }
        }
        return resumen;
    }

    // ==================== CPP / SUPPLIER PAYMENT GENERATORS ====================

    /** Clave de la cuenta de compras: contrapartida de la CxP con OC. Ya no se preselecciona en la CxP manual (T-054). */
    public static final String CLAVE_CPP_CUENTA_COMPRAS = "CPP_CUENTA_COMPRAS";
    /**
     * Clave de la cuenta de compras de mercadería (5.3.01.001, sistema periódico, ADR-067): la propone T-053 en las
     * líneas de mercadería. Como CPP_CUENTA_COMPRAS, es una cuenta de gasto elegible como cuenta de línea.
     */
    public static final String CLAVE_COMPRAS_MERCADERIA = "COMPRAS_MERCADERIA";
    /** Clave de la cuenta de proveedores (CR en compra, DR en pago a proveedor). */
    public static final String CLAVE_CPP_CUENTA_POR_PAGAR = "CPP_CUENTA_POR_PAGAR";
    /** Clave de la cuenta de IVA crédito fiscal (DR en compra). */
    public static final String CLAVE_CPP_IVA_CREDITO_FISCAL = "CPP_IVA_CREDITO_FISCAL";
    /**
     * Prefijo de las claves de banco/caja de pagos a proveedor. Desde ADR-018 (V30) solo existe
     * CPP_BANCO_EFECTIVO; los medios bancarios usan la hoja de la cuenta bancaria de origen.
     */
    public static final String PREFIJO_CPP_BANCO = "CPP_BANCO_";
    /** Caja de los pagos a proveedor en efectivo. */
    public static final String CLAVE_CPP_BANCO_EFECTIVO = "CPP_BANCO_EFECTIVO";

    /**
     * Genera y contabiliza el asiento de compra de una CxP (ADR-011: montos en CRC; ADR-015: toda
     * CxP genera su asiento al crearse).
     *
     * Toda CxP, con o sin orden de compra (T-053), se contabiliza por líneas:
     * (ADR-016, T-054/ADR-067 §3) cada línea con su cuenta:
     *   DR cuenta de cada línea    — Σ (base + IVA no acreditable) de las líneas de esa cuenta, agrupado por cuenta
     *   DR CPP_IVA_CREDITO_FISCAL  — Σ IVA acreditable (solo si &gt; 0)
     *   CR CPP_CUENTA_POR_PAGAR    — cpp.monto
     *
     * tc = cpp.tipoCambio (en la CxP con OC, heredado de la OC); 1 si la CxP está en CRC. Cada importe
     * se convierte con HALF_UP a 2 decimales y la diferencia de redondeo (hasta 0,01 por importe convertido) se
     * lleva a la línea de compras/gasto (en la CxP manual, a la cuenta de mayor débito), con el mismo criterio que
     * el asiento de venta.
     *
     * Fecha (ADR-014): cpp.fechaEmision (la del comprobante del proveedor) y, si falta (CxP heredada), oc.fechaRecepcion;
     * nunca la del sistema.
     *
     * @param cpp la CuentaPorPagar recién guardada
     * @return el asiento contabilizado
     * @throws IllegalStateException si a la CxP le faltan las líneas, no hay
     *                               fecha de emisión ni de recepción, falta una clave contable, el tipo de
     *                               cambio o el asiento no cuadra
     */
    @Transactional
    public AsientoContable generarAsientoCompra(CuentaPorPagar cpp) {
        // T-053: toda CxP (con o sin orden de compra) lleva líneas con su cuenta; el asiento sale de ellas (ADR-067)
        if (cpp.getLineas() == null || cpp.getLineas().isEmpty()) {
            throw new IllegalStateException("La cuenta por pagar " + cpp.getNumero()
                + " requiere líneas con su cuenta contable para generar su asiento de compra (ADR-067)");
        }
        var oc = cpp.getOrdenCompra();
        BigDecimal total = cpp.getMonto();
        String concepto = oc != null
            ? "Compra según OC " + oc.getNumero() + " - " + cpp.getProveedor().getNombre()
                + " - " + cpp.getNumeroComprobanteProveedor()
            : "CxP manual " + cpp.getNumero() + " - " + cpp.getProveedor().getNombre() + " - " + cpp.getDescripcion();
        String referencia = oc != null ? "OC " + oc.getNumero() + " CxP " + cpp.getNumero() : "CxP " + cpp.getNumero();
        LocalDate fecha = fechaAsientoCompra(cpp);

        MonedaFE moneda = ConversionMoneda.oCrc(cpp.getMoneda() != null ? cpp.getMoneda()
            : (oc != null ? oc.getMoneda() : null));
        BigDecimal tipoCambio = tipoCambioDocumento(moneda,
            cpp.getTipoCambio() != null ? cpp.getTipoCambio() : (oc != null ? oc.getTipoCambio() : null),
            "La cuenta por pagar " + cpp.getNumero());

        BigDecimal totalCrc = convertirACrc(total, tipoCambio);
        CuentaContable cuentaPorPagar  = resolverCuenta(CLAVE_CPP_CUENTA_POR_PAGAR);

        AsientoContable asiento = new AsientoContable();
        // La fecha del asiento es la del documento, o el primer período abierto si está cerrado (ADR-079 §3b)
        validarPeriodoAsiento(fecha, fecha, PoliticaPeriodoCerrado.CORRER_A_PRIMER_ABIERTO,
            asiento, "Cuenta por pagar " + cpp.getNumero());
        asiento.setConcepto(truncar(concepto, 500));
        asiento.setTipo(TipoAsiento.AUTOMATICO_COMPRA);
        asiento.setEstado(EstadoAsiento.BORRADOR);
        asiento.setCuentaPorPagar(cpp);

        List<DetalleAsiento> detalles = new ArrayList<>();
        agregarDebitosPorLineas(asiento, cpp, tipoCambio, totalCrc, referencia, detalles);

        // CR Cuentas por Pagar (total)
        detalles.add(linea(asiento, cuentaPorPagar, null, totalCrc,
            "Cuentas por Pagar — " + cpp.getProveedor().getNombre()));

        asiento.setDetalles(detalles);

        validarCuadre(asiento, "compra");

        AsientoContable guardado = asientoRepository.save(asiento);
        guardado.contabilizar();
        guardado = asientoRepository.save(guardado);

        log.info("Purchase journal entry {} posted for CPP {}", guardado.getNumero(), cpp.getNumero());
        return guardado;
    }

    /**
     * Débitos del asiento de una CxP manual (T-054, ADR-067 §3): un débito por cuenta de línea con Σ (base + IVA no
     * acreditable) y un débito a IVA crédito fiscal por Σ del acreditable (si es mayor que 0). Cada importe se convierte a
     * CRC por separado y la diferencia contra el total convertido (redondeo) se lleva a la cuenta de mayor débito.
     */
    private void agregarDebitosPorLineas(AsientoContable asiento, CuentaPorPagar cpp, BigDecimal tipoCambio,
                                         BigDecimal totalCrc, String referencia, List<DetalleAsiento> detalles) {
        Map<Long, CuentaContable> cuentas = new LinkedHashMap<>();
        Map<Long, BigDecimal> debitos = new LinkedHashMap<>();
        BigDecimal acreditable = BigDecimal.ZERO;
        for (CuentaPorPagarLinea l : cpp.getLineas()) {
            if (l.getCuentaContable() == null) {
                throw new IllegalStateException("La línea " + l.getNumeroLinea() + " de la cuenta por pagar " + cpp.getNumero()
                    + " no tiene cuenta contable");
            }
            Long cuentaId = l.getCuentaContable().getIdCuenta();
            cuentas.putIfAbsent(cuentaId, l.getCuentaContable());
            debitos.merge(cuentaId, l.getBase().add(l.getIvaNoAcreditable()), BigDecimal::add);
            acreditable = acreditable.add(l.getIvaAcreditable());
        }
        Map<Long, BigDecimal> debitosCrc = new LinkedHashMap<>();
        BigDecimal suma = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> e : debitos.entrySet()) {
            BigDecimal crc = convertirACrc(e.getValue(), tipoCambio);
            debitosCrc.put(e.getKey(), crc);
            suma = suma.add(crc);
        }
        BigDecimal acreditableCrc = convertirACrc(acreditable, tipoCambio);
        suma = suma.add(acreditableCrc);

        // Ajuste del centavo: hasta 0,01 por importe convertido; va a la cuenta de mayor débito
        BigDecimal diferencia = totalCrc.subtract(suma);
        BigDecimal tolerancia = new BigDecimal("0.01").multiply(BigDecimal.valueOf(debitosCrc.size() + 1L))
            .max(TOLERANCIA_REDONDEO);
        if (diferencia.signum() != 0 && diferencia.abs().compareTo(tolerancia) <= 0) {
            Long mayor = null;
            for (Map.Entry<Long, BigDecimal> e : debitosCrc.entrySet()) {
                if (mayor == null || e.getValue().compareTo(debitosCrc.get(mayor)) > 0) {
                    mayor = e.getKey();
                }
            }
            debitosCrc.merge(mayor, diferencia, BigDecimal::add);
        }

        for (Map.Entry<Long, BigDecimal> e : debitosCrc.entrySet()) {
            if (e.getValue().signum() > 0) {
                detalles.add(linea(asiento, cuentas.get(e.getKey()), e.getValue(), null, "Compras — " + referencia));
            }
        }
        if (acreditableCrc.signum() > 0) {
            detalles.add(linea(asiento, resolverCuenta(CLAVE_CPP_IVA_CREDITO_FISCAL), acreditableCrc, null,
                "IVA Crédito Fiscal — " + referencia));
        }
    }

    /**
     * Cuenta que se propone en las líneas de mercadería de una CxP de orden de compra (T-053, ADR-067): la del parámetro
     * contable COMPRAS_MERCADERIA. Vacío si el parámetro no está configurado o su cuenta no es una hoja utilizable: la
     * interfaz no propone ninguna y la CxP se puede registrar igual (no hay valor por defecto, ADR-024).
     */
    @Transactional(readOnly = true)
    public Optional<CuentaContable> cuentaPropuestaMercaderia() {
        return parametroContableRepository.findByClave(CLAVE_COMPRAS_MERCADERIA)
            .map(ParametroContable::getCuentaContable)
            .filter(c -> motivoNoEsHojaUtilizable(c) == null);
    }

    /**
     * Cuentas elegibles como contrapartida de una CxP manual (ADR-016), ordenadas por código: hojas
     * (activas, que aceptan movimientos y sin subcuentas, ADR-017), de tipo EGRESO o ACTIVO, que no
     * sean hojas de cuentas bancarias (ADR-018) y que no estén asignadas a ninguna clave de
     * parametros_contables salvo CPP_CUENTA_COMPRAS y COMPRAS_MERCADERIA (ADR-022, T-054, con los parámetros vigentes).
     * Es la lista de cuentas elegibles para las líneas de una CxP manual (T-054): ninguna se propone por defecto.
     */
    public List<CuentaContable> obtenerCuentasContrapartidaCxpManual() {
        Map<Long, String> excluidas = cuentasExcluidasDeContrapartida();
        Set<Long> agrupadoras = new HashSet<>(cuentaRepository.findIdsCuentasConSubcuentas());
        return cuentaRepository.findByAceptaMovimientosAndActiva(true, true).stream()
            .filter(c -> c.getTipo() == TipoCuenta.EGRESO || c.getTipo() == TipoCuenta.ACTIVO)
            .filter(c -> !agrupadoras.contains(c.getIdCuenta()))
            .filter(c -> !excluidas.containsKey(c.getIdCuenta()))
            .sorted(Comparator.comparing(CuentaContable::getCodigo))
            .toList();
    }

    /**
     * Valida la cuenta de una línea de CxP manual (ADR-016, T-054) con las mismas reglas de
     * {@link #obtenerCuentasContrapartidaCxpManual()}: una hoja (sin subcuentas) activa que acepta movimientos.
     * @param cuentaId id de la cuenta elegida
     * @return la cuenta validada
     * @throws IllegalArgumentException si falta, no existe, está inactiva, no acepta movimientos, tiene
     *                                  subcuentas, no es de tipo EGRESO o ACTIVO, es la hoja de una cuenta
     *                                  bancaria o está asignada a una clave de parametros_contables distinta
     *                                  de CPP_CUENTA_COMPRAS y COMPRAS_MERCADERIA (ADR-022)
     */
    public CuentaContable validarContrapartidaCxpManual(Long cuentaId) {
        if (cuentaId == null) {
            throw new IllegalArgumentException("La línea de la cuenta por pagar requiere una cuenta contable");
        }
        CuentaContable cuenta = cuentaRepository.findById(cuentaId)
            .orElseThrow(() -> new IllegalArgumentException("Cuenta contable no encontrada: " + cuentaId));
        String etiqueta = cuenta.getCodigo() + " - " + cuenta.getNombre();
        if (!Boolean.TRUE.equals(cuenta.getActiva())) {
            throw new IllegalArgumentException("La cuenta " + etiqueta + " está inactiva");
        }
        if (!Boolean.TRUE.equals(cuenta.getAceptaMovimientos())) {
            throw new IllegalArgumentException("La cuenta " + etiqueta + " no acepta movimientos");
        }
        if (tieneSubcuentas(cuenta)) {
            throw new IllegalArgumentException("La cuenta " + etiqueta
                + " tiene subcuentas (es agrupadora); la cuenta de una línea de CxP manual debe ser una cuenta hoja");
        }
        if (cuenta.getTipo() != TipoCuenta.EGRESO && cuenta.getTipo() != TipoCuenta.ACTIVO) {
            throw new IllegalArgumentException("La cuenta " + etiqueta + " es de tipo "
                + (cuenta.getTipo() != null ? cuenta.getTipo().name() : "sin tipo")
                + "; la contrapartida de una CxP manual debe ser de tipo EGRESO o ACTIVO");
        }
        String clave = cuentasExcluidasDeContrapartida().get(cuenta.getIdCuenta());
        if (clave != null) {
            throw new IllegalArgumentException("La cuenta " + etiqueta + " está configurada como " + clave
                + " y no puede usarse como contrapartida de una CxP manual");
        }
        return cuenta;
    }

    /**
     * Id de cuenta → motivo que la excluye como contrapartida (ADR-022): la clave de
     * parametros_contables que la usa (cualquier clave vigente; las cuentas de CPP_CUENTA_COMPRAS y de
     * COMPRAS_MERCADERIA son las únicas permitidas), o la cuenta bancaria cuya hoja es (ADR-018: las hojas bancarias no tienen clave).
     */
    private Map<Long, String> cuentasExcluidasDeContrapartida() {
        Map<Long, String> excluidas = new HashMap<>();
        Set<Long> permitidas = new HashSet<>();
        for (ParametroContable p : parametroContableRepository.findAllWithCuentas()) {
            if (p.getCuentaContable() == null) {
                continue;
            }
            if (CLAVE_CPP_CUENTA_COMPRAS.equals(p.getClave()) || CLAVE_COMPRAS_MERCADERIA.equals(p.getClave())) {
                permitidas.add(p.getCuentaContable().getIdCuenta());
            } else {
                excluidas.putIfAbsent(p.getCuentaContable().getIdCuenta(), p.getClave());
            }
        }
        permitidas.forEach(excluidas::remove);
        List<Object[]> hojasBancarias = cuentaRepository.findCuentasDeCuentasBancarias();
        if (hojasBancarias != null) {
            for (Object[] fila : hojasBancarias) {
                if (fila != null && fila[0] != null) {
                    excluidas.putIfAbsent(((Number) fila[0]).longValue(), "cuenta bancaria " + fila[1]);
                }
            }
        }
        return excluidas;
    }

    /**
     * Fecha del asiento de compra (ADR-014): la de emisión de la CxP; si falta, la de recepción de
     * la OC. Nunca la fecha del sistema.
     * @throws IllegalStateException si no hay ninguna de las dos
     */
    private LocalDate fechaAsientoCompra(CuentaPorPagar cpp) {
        if (cpp.getFechaEmision() != null) {
            return cpp.getFechaEmision();
        }
        LocalDate fechaRecepcion = cpp.getOrdenCompra() != null ? cpp.getOrdenCompra().getFechaRecepcion() : null;
        return fechaEconomica(fechaRecepcion, "La cuenta por pagar " + cpp.getNumero(),
            "fechaEmision ni fechaRecepcion de la orden de compra");
    }

    /**
     * Genera y contabiliza el asiento de un pago a proveedor (ADR-011: montos en CRC).
     *
     * Estructura:
     *   DR CPP_CUENTA_POR_PAGAR          — montoAplicado × cpp.tipoCambio
     *   CR hoja de la cuenta bancaria de origen (TRANSFERENCIA, CHEQUE, SINPE, DEPOSITO; ADR-018) o
     *      CPP_BANCO_EFECTIVO (EFECTIVO) — monto del pago en CRC al tipo de cambio del pago
     *   DR DIFERENCIAL_CAMBIARIO_GASTO   — si se pagaron más colones de los registrados en la CxP
     *   CR DIFERENCIAL_CAMBIARIO_INGRESO — si se pagaron menos colones
     *
     * Pagos anteriores a ADR-011 (sin moneda/tipoCambio/montoAplicado) se tratan como pagos en la
     * moneda de la CxP a su tipo de cambio: sin diferencial.
     *
     * Fecha (ADR-014): la del pago (pagoProveedor.fecha), nunca la del sistema.
     *
     * @param pago el PagoProveedor recién guardado
     * @return el asiento contabilizado
     * @throws IllegalStateException si el pago no tiene fecha, falta una clave contable, un pago por medio
     *                               bancario no tiene cuenta bancaria de origen (sin respaldo, ADR-014/018) o su
     *                               hoja no es una hoja activa, o el asiento no cuadra
     */
    @Transactional
    public AsientoContable generarAsientoPagoProveedor(PagoProveedor pago, LocalDate fechaContable, PoliticaPeriodoCerrado politica) {
        LocalDate fechaDoc = fechaEconomica(pago.getFecha(), "El pago a proveedor " + pago.getNumero(), "fecha");
        LocalDate fecha = fechaContable != null ? fechaContable : fechaDoc;

        if (pago.getMetodoPago() == null) {
            throw new IllegalStateException("El pago a proveedor " + pago.getNumero() + " no tiene método de pago");
        }
        CuentaContable cuentaPorPagar = resolverCuenta(CLAVE_CPP_CUENTA_POR_PAGAR);
        CuentaContable cuentaBanco    = cuentaCreditoPagoProveedor(pago);

        CuentaPorPagar cpp = pago.getCuentaPorPagar();
        MonedaFE monedaCuenta = ConversionMoneda.oCrc(cpp != null ? cpp.getMoneda() : null);
        BigDecimal tipoCambioCuenta = tipoCambioDocumento(monedaCuenta, cpp != null ? cpp.getTipoCambio() : null,
            "La cuenta por pagar " + (cpp != null ? cpp.getNumero() : ""));
        MonedaFE monedaPago = pago.getMoneda() != null ? pago.getMoneda() : monedaCuenta;

        MonedaFE extranjera;
        try {
            extranjera = ConversionMoneda.monedaExtranjera(monedaPago, monedaCuenta);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
        BigDecimal tipoCambioPago = extranjera == MonedaFE.CRC ? BigDecimal.ONE
            : (pago.getTipoCambio() != null ? pago.getTipoCambio() : tipoCambioCuenta);
        if (tipoCambioPago == null || tipoCambioPago.signum() <= 0) {
            throw new IllegalStateException("El pago " + pago.getNumero()
                + " requiere un tipo de cambio mayor a 0 para contabilizarse en CRC");
        }

        BigDecimal montoAplicado = pago.getMontoAplicado() != null
            ? pago.getMontoAplicado()
            : ConversionMoneda.montoAplicado(pago.getMonto(), monedaPago, monedaCuenta, tipoCambioPago);
        BigDecimal cxpCrc = convertirACrc(montoAplicado, tipoCambioCuenta);
        BigDecimal bancoCrc = ConversionMoneda.montoEnCrc(pago.getMonto(), monedaPago, tipoCambioPago);

        AsientoContable asiento = new AsientoContable();
        PoliticaPeriodoCerrado pol = politica != null ? politica : PoliticaPeriodoCerrado.RECHAZAR;
        validarPeriodoAsiento(fecha, fechaDoc, pol, asiento,
            pol == PoliticaPeriodoCerrado.CORRER_A_PRIMER_ABIERTO ? "Compra de contado " + pago.getNumero() : null);
        asiento.setConcepto("Pago proveedor " + pago.getNumero() + " — " + pago.getMetodoPago());
        asiento.setTipo(TipoAsiento.AUTOMATICO_GASTO);
        asiento.setEstado(EstadoAsiento.BORRADOR);
        asiento.setPagoProveedor(pago);

        List<DetalleAsiento> detalles = new ArrayList<>();

        // DR Cuentas por Pagar (lo que se rebaja de la CxP, a su tipo de cambio)
        detalles.add(linea(asiento, cuentaPorPagar, cxpCrc, null, "Pago a proveedor — " + pago.getNumero()));

        // CR hoja de la cuenta bancaria de origen o caja (lo que salió en CRC, al tipo de cambio del pago)
        detalles.add(linea(asiento, cuentaBanco, null, bancoCrc, truncar(pago.getMetodoPago() + " — " + pago.getNumero()
            + (pago.getCuentaBancariaOrigen() != null && pago.getMetodoPago().requiereCuentaBancaria()
                ? " — " + pago.getCuentaBancariaOrigen().getEntidad() : ""), 500)));

        // Diferencial cambiario: ganancia si se pagaron menos colones de los registrados
        agregarDiferencialCambiario(asiento, detalles, cxpCrc.subtract(bancoCrc), "Pago proveedor " + pago.getNumero());

        asiento.setDetalles(detalles);

        validarCuadre(asiento, "pago a proveedor");

        AsientoContable guardado = asientoRepository.save(asiento);
        guardado.contabilizar();
        guardado = asientoRepository.save(guardado);

        log.info("Supplier payment journal entry {} posted for pago {}", guardado.getNumero(), pago.getNumero());
        return guardado;
    }

    @Transactional
    public AsientoContable generarAsientoPagoProveedor(PagoProveedor pago) {
        return generarAsientoPagoProveedor(pago, null, PoliticaPeriodoCerrado.RECHAZAR);
    }

    /**
     * Cuenta que se acredita en un pago a proveedor (ADR-018): la hoja de la cuenta bancaria de origen
     * para TRANSFERENCIA, CHEQUE, SINPE y DEPOSITO; la clave CPP_BANCO_EFECTIVO para EFECTIVO.
     * @throws IllegalStateException si un pago por medio bancario no tiene cuenta bancaria (sin respaldo)
     */
    private CuentaContable cuentaCreditoPagoProveedor(PagoProveedor pago) {
        if (!pago.getMetodoPago().requiereCuentaBancaria()) {
            return resolverCuenta(CLAVE_CPP_BANCO_EFECTIVO);
        }
        CuentaBancaria origen = pago.getCuentaBancariaOrigen();
        if (origen == null) {
            throw new IllegalStateException("El pago a proveedor " + pago.getNumero() + " por " + pago.getMetodoPago()
                + " no tiene cuenta bancaria de origen; no se puede contabilizar sin ella (ADR-018)");
        }
        return cuentaContableDeCuentaBancaria(origen, "el pago a proveedor " + pago.getNumero());
    }

    /**
     * Revierte los asientos vigentes de un pago a proveedor (ADR-008 regla 4, ADR-011).
     * @param pago   Pago a proveedor origen
     * @param motivo Motivo de la reversión
     * @return Asientos de reversión generados (vacío si el pago no estaba contabilizado)
     */
    @Transactional
    public List<AsientoContable> revertirAsientoPagoProveedor(PagoProveedor pago, String motivo) {
        List<AsientoContable> reversiones = new ArrayList<>();
        if (pago.getId() == null) {
            return reversiones;
        }
        for (AsientoContable vigente : asientoRepository.findAsientosPagoProveedorVigentes(pago.getId())) {
            reversiones.add(generarAsientoReversion(vigente, motivo));
        }
        return reversiones;
    }

    /**
     * Revierte el asiento de compra vigente de una cuenta por pagar anulada (ADR-023, T-052). La reversión se fecha el
     * día de la anulación, como la de las facturas, hasta que se decida el período fiscal (P-018/P-068).
     * @param cpp    CxP origen
     * @param motivo Motivo de la reversión
     * @return Asientos de reversión generados (vacío si la CxP no tenía asiento, p. ej. una CxP heredada)
     */
    @Transactional
    public List<AsientoContable> revertirAsientoCompra(CuentaPorPagar cpp, String motivo) {
        List<AsientoContable> reversiones = new ArrayList<>();
        if (cpp.getId() == null) {
            return reversiones;
        }
        for (AsientoContable vigente : asientoRepository.findAsientosCompraVigentes(cpp.getId())) {
            reversiones.add(generarAsientoReversion(vigente, motivo));
        }
        return reversiones;
    }

    /**
     * Tipo de cambio de un documento (CxP/OC) a CRC: 1 si está en CRC; el indicado en otro caso.
     * @throws IllegalStateException si la moneda es extranjera y el tipo de cambio es nulo o &lt;= 0
     */
    private static BigDecimal tipoCambioDocumento(MonedaFE moneda, BigDecimal tipoCambio, String documento) {
        if (moneda == MonedaFE.CRC) {
            return BigDecimal.ONE;
        }
        if (tipoCambio == null || tipoCambio.signum() <= 0) {
            throw new IllegalStateException(String.format(
                "%s está en %s y requiere un tipo de cambio mayor a 0 para contabilizarse en CRC",
                documento, moneda.getCodigo()));
        }
        return tipoCambio;
    }

    /**
     * Generates a balanced payroll journal entry for a Nomina in APROBADA state.
     *
     * Entry structure (lines with amount 0 are omitted):
     *   DR NOMINA_GASTO_SUELDOS                  — nomina.totalBruto
     *   DR NOMINA_GASTO_CARGAS_SOCIALES          — nomina.totalCcssPatronal (employer CCSS cost, ADR-017)
     *   DR NOMINA_APORTE_PATRONAL_ASE_GASTO      — sum(detalles.aportePatronalSolidarista) (ADR-013)
     *   DR NOMINA_GASTO_CARGAS_SOCIALES          — sum(detalles.insRiesgosPatronal) (ADR-033)
     *   CR NOMINA_CCSS_POR_PAGAR                 — sum(detalles.ccssObrero)
     *   CR NOMINA_RENTA_POR_PAGAR                — sum(detalles.impuestoRenta)
     *   CR NOMINA_SOLIDARISTA_POR_PAGAR          — sum(detalles.solidarista) (ADR-013)
     *   CR NOMINA_PENSION_ALIMENTARIA_POR_PAGAR  — sum(detalles.pensionAlimentaria) (ADR-013)
     *   CR NOMINA_SALARIOS_POR_PAGAR             — nomina.totalNeto
     *   CR NOMINA_CCSS_PATRONAL_POR_PAGAR        — nomina.totalCcssPatronal
     *   CR NOMINA_APORTE_PATRONAL_ASE_POR_PAGAR  — sum(detalles.aportePatronalSolidarista) (ADR-013)
     *   CR NOMINA_INS_POR_PAGAR                  — sum(detalles.insRiesgosPatronal) (ADR-033)
     *
     * Balance: totalBruto = ccssObrero + renta + solidarista + pension + totalNeto; the
     * employer CCSS, ASE and INS riesgos del trabajo charges are posted as DR expense / CR liability pairs.
     *
     * The employer CCSS contribution is an expense of its own (5.1.02.003 Cargas Sociales Patronales,
     * ADR-017), no longer debited to the salaries expense. The employer INS riesgos del trabajo
     * charge (ADR-033) is not an employee deduction: it is a separate DR/CR pair, present only when
     * its total is greater than zero.
     *
     * The six base keys (including NOMINA_GASTO_CARGAS_SOCIALES) are always required. The
     * solidarista, pensión, ASE and INS keys are resolved only when the corresponding total is greater
     * than zero. Every key must point to a leaf account (see {@link #resolverCuenta(String)}).
     *
     * Date (ADR-014): the entry is dated with nomina.periodoFin (accrual date, the same date used to
     * resolve the CCSS, income tax and ASE rates), never with the system date. nomina.fechaPago is
     * reserved for the future payroll payment entry.
     *
     * @param nomina the approved Nomina to post
     * @return the posted AsientoContable
     * @throws IllegalStateException if the nomina has no periodoFin, a required NOMINA_* key is not
     *         configured, or the entry does not balance (the message includes Debe, Haber and the difference)
     */
    @Transactional
    public AsientoContable generarAsientoNomina(Nomina nomina) {
        LocalDate fecha = fechaEconomica(nomina.getPeriodoFin(), "La nómina " + nomina.getNumero(), "periodoFin");

        // Resolve the 6 base accounts — fail fast if any missing
        CuentaContable cuentaGastoSueldos  = resolverCuenta("NOMINA_GASTO_SUELDOS");
        CuentaContable cuentaCargasSociales = resolverCuenta("NOMINA_GASTO_CARGAS_SOCIALES");
        CuentaContable cuentaCcssPatronal  = resolverCuenta("NOMINA_CCSS_PATRONAL_POR_PAGAR");
        CuentaContable cuentaCcssObrero    = resolverCuenta("NOMINA_CCSS_POR_PAGAR");
        CuentaContable cuentaRenta         = resolverCuenta("NOMINA_RENTA_POR_PAGAR");
        CuentaContable cuentaSalarios      = resolverCuenta("NOMINA_SALARIOS_POR_PAGAR");

        List<DetalleNomina> lineasNomina = nomina.getDetalles() != null ? nomina.getDetalles() : List.of();
        BigDecimal totalCcssObrero  = sumarDetallesNomina(lineasNomina, DetalleNomina::getCcssObrero);
        BigDecimal totalIns         = sumarDetallesNomina(lineasNomina, DetalleNomina::getInsRiesgosPatronal);
        BigDecimal totalRenta       = sumarDetallesNomina(lineasNomina, DetalleNomina::getImpuestoRenta);
        BigDecimal totalSolidarista = sumarDetallesNomina(lineasNomina, DetalleNomina::getSolidarista);
        BigDecimal totalPension     = sumarDetallesNomina(lineasNomina, DetalleNomina::getPensionAlimentaria);
        BigDecimal totalAporteAse   = sumarDetallesNomina(lineasNomina, DetalleNomina::getAportePatronalSolidarista);

        // Optional accounts (ADR-013) — resolved only when they will be used
        CuentaContable cuentaSolidarista = totalSolidarista.signum() > 0
                ? resolverCuenta("NOMINA_SOLIDARISTA_POR_PAGAR") : null;
        CuentaContable cuentaPension = totalPension.signum() > 0
                ? resolverCuenta("NOMINA_PENSION_ALIMENTARIA_POR_PAGAR") : null;
        CuentaContable cuentaAseGasto = totalAporteAse.signum() > 0
                ? resolverCuenta("NOMINA_APORTE_PATRONAL_ASE_GASTO") : null;
        CuentaContable cuentaAsePorPagar = totalAporteAse.signum() > 0
                ? resolverCuenta("NOMINA_APORTE_PATRONAL_ASE_POR_PAGAR") : null;
        CuentaContable cuentaIns = totalIns.signum() > 0
                ? resolverCuenta("NOMINA_INS_POR_PAGAR") : null;

        AsientoContable asiento = new AsientoContable();
        validarPeriodoAsiento(fecha, null, PoliticaPeriodoCerrado.RECHAZAR, asiento, null);
        asiento.setConcepto("Nómina " + nomina.getNumero() + " — período "
                + nomina.getPeriodoInicio() + " / " + nomina.getPeriodoFin());
        asiento.setTipo(TipoAsiento.AUTOMATICO_NOMINA);
        asiento.setEstado(EstadoAsiento.BORRADOR);
        asiento.setNomina(nomina);

        List<DetalleAsiento> detalles = new ArrayList<>();
        String numero = nomina.getNumero();

        // Debits
        agregarLineaNomina(detalles, asiento, cuentaGastoSueldos, nomina.getTotalBruto(), true,
                "Sueldos brutos — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaCargasSociales, nomina.getTotalCcssPatronal(), true,
                "Carga patronal CCSS — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaAseGasto, totalAporteAse, true,
                "Aporte patronal asociación solidarista — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaCargasSociales, totalIns, true,
                "Carga patronal INS riesgos del trabajo — " + numero);

        // Credits
        agregarLineaNomina(detalles, asiento, cuentaCcssObrero, totalCcssObrero, false,
                "CCSS obrero por pagar — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaRenta, totalRenta, false,
                "Impuesto renta por pagar — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaSolidarista, totalSolidarista, false,
                "Ahorro obrero solidarista por pagar — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaPension, totalPension, false,
                "Pensiones alimentarias por pagar — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaSalarios, nomina.getTotalNeto(), false,
                "Salarios netos por pagar — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaCcssPatronal, nomina.getTotalCcssPatronal(), false,
                "CCSS patronal por pagar — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaAsePorPagar, totalAporteAse, false,
                "Aporte patronal asociación solidarista por pagar — " + numero);
        agregarLineaNomina(detalles, asiento, cuentaIns, totalIns, false,
                "INS por pagar — " + numero);

        asiento.setDetalles(detalles);

        if (!asiento.estaCuadrado()) {
            BigDecimal debe = asiento.getTotalDebe();
            BigDecimal haber = asiento.getTotalHaber();
            throw new IllegalStateException(String.format(
                    "Asiento de nómina %s no cuadra — Debe: %s, Haber: %s, diferencia: %s",
                    numero, debe, haber, debe.subtract(haber)));
        }

        AsientoContable guardado = asientoRepository.save(asiento);
        guardado.contabilizar();
        guardado = asientoRepository.save(guardado);

        log.info("Asiento de nómina {} generado y contabilizado: {}",
                nomina.getNumero(), guardado.getNumero());
        return guardado;
    }

    /** Sums one amount across the payroll lines, treating null as zero. */
    private static BigDecimal sumarDetallesNomina(List<DetalleNomina> lineas,
                                                  Function<DetalleNomina, BigDecimal> campo) {
        return lineas.stream()
                .map(campo)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Adds a debit or credit line to the payroll entry; amounts null or &lt;= 0 are skipped. */
    private static void agregarLineaNomina(List<DetalleAsiento> detalles, AsientoContable asiento,
                                           CuentaContable cuenta, BigDecimal monto, boolean debe,
                                           String descripcion) {
        if (monto == null || monto.signum() <= 0) {
            return;
        }
        DetalleAsiento linea = new DetalleAsiento();
        linea.setCuenta(cuenta);
        if (debe) {
            linea.setDebe(monto);
        } else {
            linea.setHaber(monto);
        }
        linea.setDescripcion(descripcion);
        linea.setAsiento(asiento);
        detalles.add(linea);
    }

    /**
     * Economic date of the source document for an automatic entry (ADR-014). There is no fallback
     * to the system date: a document without its date cannot be posted.
     *
     * @param fecha     the document's economic date
     * @param documento description of the document for the message (e.g. "La factura FAC-0001")
     * @param campo     name of the missing field
     * @return the date itself
     * @throws IllegalStateException if the date is null
     */
    private static LocalDate fechaEconomica(LocalDate fecha, String documento, String campo) {
        if (fecha == null) {
            throw new IllegalStateException(String.format(
                "%s no tiene %s: el asiento automático se fecha con la fecha económica del documento (ADR-014)",
                documento, campo));
        }
        return fecha;
    }

    /**
     * Resolves the CuentaContable mapped to the given accounting-event key. Applies to every
     * automatic entry (ADR-017 R1): the account must be a leaf — active, accepting movements and
     * without subaccounts (detected through the cuenta_padre_id FK).
     *
     * @param clave accounting event key (e.g. "CPP_CUENTA_COMPRAS")
     * @return the associated CuentaContable
     * @throws IllegalStateException if the key is not configured in parametros_contables, or its
     *         account is inactive, does not accept movements or has subaccounts (the message names
     *         the key and the account code)
     */
    private CuentaContable resolverCuenta(String clave) {
        CuentaContable cuenta = parametroContableRepository.findByClave(clave)
            .map(ParametroContable::getCuentaContable)
            .orElseThrow(() -> new IllegalStateException("Parámetro contable no configurado: " + clave));
        String motivo = motivoNoEsHojaUtilizable(cuenta);
        if (motivo != null) {
            throw new IllegalStateException(String.format(
                "El parámetro contable %s apunta a la cuenta %s, que %s; solo una cuenta hoja activa "
                    + "que acepta movimientos puede recibir asientos automáticos (ADR-017)",
                clave, cuenta.getCodigo(), motivo));
        }
        return cuenta;
    }

    /**
     * Motivo por el que una cuenta no puede recibir un asiento automático (ADR-017), o null si es una
     * hoja activa que acepta movimientos.
     */
    private String motivoNoEsHojaUtilizable(CuentaContable cuenta) {
        if (!Boolean.TRUE.equals(cuenta.getActiva())) {
            return "está inactiva";
        }
        if (!Boolean.TRUE.equals(cuenta.getAceptaMovimientos())) {
            return "no acepta movimientos";
        }
        if (tieneSubcuentas(cuenta)) {
            return "tiene subcuentas (es agrupadora)";
        }
        return null;
    }

    /** True si la cuenta tiene al menos una subcuenta por la FK cuenta_padre_id. */
    private boolean tieneSubcuentas(CuentaContable cuenta) {
        if (cuenta.getIdCuenta() == null) {
            return cuenta.esCuentaDeAgrupacion();
        }
        Long subcuentas = cuentaRepository.countSubcuentas(cuenta.getIdCuenta());
        return subcuentas != null && subcuentas > 0;
    }

    // ==================== UTILITIES ====================

    /**
     * Valida los detalles de un asiento.
     * @param detalles Lista de detalles
     * @throws IllegalArgumentException si hay errores de validación
     */
    private void validarDetalles(List<DetalleAsiento> detalles) {
        if (detalles == null) {
            return;
        }
        
        for (DetalleAsiento detalle : detalles) {
            if (detalle.getCuenta() == null) {
                throw new IllegalArgumentException("Todos los detalles deben tener una cuenta");
            }
            
            CuentaContable cuenta = cuentaRepository.findById(detalle.getCuenta().getIdCuenta())
                .orElseThrow(() -> new IllegalArgumentException("Cuenta no encontrada: " + detalle.getCuenta().getIdCuenta()));
            String etiqueta = cuenta.getCodigo() + " - " + cuenta.getNombre();
            
            if (!Boolean.TRUE.equals(cuenta.getActiva())) {
                throw new IllegalArgumentException("La cuenta " + etiqueta + " está inactiva");
            }
            if (!Boolean.TRUE.equals(cuenta.getAceptaMovimientos())) {
                throw new IllegalArgumentException("La cuenta " + etiqueta + " no acepta movimientos directos");
            }
            if (tieneSubcuentas(cuenta)) {
                throw new IllegalArgumentException("La cuenta " + etiqueta
                    + " tiene subcuentas (es agrupadora); un asiento solo admite cuentas hoja");
            }
        }
    }
    
    /**
     * Rechaza un asiento sin fecha: no se rellena con la fecha del sistema (mismo criterio que ADR-014).
     */
    private static void validarFechaPresente(LocalDate fecha) {
        if (fecha == null) {
            throw new IllegalArgumentException("La fecha del asiento es obligatoria");
        }
    }

    private LocalDate validarPeriodoAsiento(LocalDate fecha, LocalDate fechaOriginal,
            PoliticaPeriodoCerrado politica, AsientoContable destino, String origen) {
        LocalDate efectiva = validadorPeriodo.aplicar(fecha, fechaOriginal, politica, destino, origen);
        // ADR-081 §3: el número sale de la fecha definitiva (tras el corrimiento) y de su año; uno existente no cambia
        if (destino != null && (destino.getNumero() == null || destino.getNumero().isEmpty())) {
            destino.setNumero(numeracion.asiento(efectiva));
        }
        return efectiva;
    }
}
