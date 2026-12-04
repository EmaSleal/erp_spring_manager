package api.astro.whats_orders_manager.modules.facturacion.service.impl;

import api.astro.whats_orders_manager.modules.cliente.model.Cliente;
import api.astro.whats_orders_manager.modules.cliente.repository.ClienteRepository;
import api.astro.whats_orders_manager.modules.configuracion.model.CuentaBancaria;
import api.astro.whats_orders_manager.modules.configuracion.service.CuentaBancariaService;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
import api.astro.whats_orders_manager.modules.facturacion.dto.EstadoCuentaClienteDTO;
import api.astro.whats_orders_manager.modules.facturacion.dto.FacturaDetalleDTO;
import api.astro.whats_orders_manager.modules.facturacion.dto.PagoDTO;
import api.astro.whats_orders_manager.modules.facturacion.dto.ReporteCajaDTO;
import api.astro.whats_orders_manager.modules.facturacion.dto.mapper.FacturaMapper;
import api.astro.whats_orders_manager.modules.facturacion.dto.mapper.PagoMapper;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoPago;
import api.astro.whats_orders_manager.modules.facturacion.enums.TipoPago;
import api.astro.whats_orders_manager.modules.facturacion.enums.MetodoPago;
import api.astro.whats_orders_manager.modules.facturacion.model.Factura;
import api.astro.whats_orders_manager.modules.facturacion.model.Pago;
import api.astro.whats_orders_manager.modules.facturacion.repository.FacturaRepository;
import api.astro.whats_orders_manager.modules.facturacion.repository.PagoRepository;
import api.astro.whats_orders_manager.modules.facturacion.service.NumeroPagoGeneratorService;
import api.astro.whats_orders_manager.modules.facturacion.service.NotaFacturaPrecondiciones;
import api.astro.whats_orders_manager.modules.facturacion.service.PagoService;
import api.astro.whats_orders_manager.modules.facturacion.service.TipoCambioService;
import api.astro.whats_orders_manager.modules.facturacion.util.ConversionMoneda;
import jakarta.persistence.EntityNotFoundException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Implementación del servicio de pagos.
 * Gestiona el ciclo de vida completo de los pagos y su relación con las facturas.
 * 
 * @author Sistema ERP
 * @version 1.0
 * @since Sprint 5 - Fase 1
 */
@Slf4j
@Service
@Transactional
public class PagoServiceImpl implements PagoService {
    
    @Autowired
    private PagoRepository pagoRepository;
    
    @Autowired
    private FacturaRepository facturaRepository;
    
    @Autowired
    private ClienteRepository clienteRepository;
    
    @Autowired
    private NumeroPagoGeneratorService numeroPagoGenerator;

    @Autowired
    private PagoMapper pagoMapper;

    @Autowired
    private FacturaMapper facturaMapper;

    @Autowired
    private AsientoContableService asientoContableService;

    @Autowired
    private TipoCambioService tipoCambioService;

    @Autowired
    private CuentaBancariaService cuentaBancariaService;

    @Autowired
    private NotaFacturaPrecondiciones notaFacturaPrecondiciones;

    /** Reloj de la aplicación en America/Costa_Rica: de él salen «hoy» y la fecha de los pagos (T-050, ADR-060). */
    @Autowired
    private Clock clock;

    // ==================== OPERACIONES CRUD ====================
    
    @Override
    @Transactional(readOnly = true)
    public List<Pago> findAll() {
        log.debug("Obteniendo todos los pagos");
        return pagoRepository.findAll();
    }
    
    @Override
    @Transactional(readOnly = true)
    public Page<Pago> findAll(Pageable pageable) {
        log.debug("Obteniendo pagos paginados - Página: {}, Tamaño: {}", 
            pageable.getPageNumber(), pageable.getPageSize());
        return pagoRepository.findAll(pageable);
    }
    
    @Override
    @Transactional(readOnly = true)
    public Page<PagoDTO> findAllAsDTO(Pageable pageable) {
        log.debug("Obteniendo pagos como DTOs paginados - Página: {}, Tamaño: {}", 
            pageable.getPageNumber(), pageable.getPageSize());
        return pagoRepository.findAllAsDTO(pageable);
    }
    
    @Override
    @Transactional(readOnly = true)
    public Optional<Pago> findById(Long id) {
        log.debug("Buscando pago por ID: {}", id);
        return pagoRepository.findById(id);
    }
    
    @Override
    @Transactional
    public void deleteById(Long id) {
        log.info("Eliminando pago con ID: {}", id);
        
        Optional<Pago> pagoOpt = pagoRepository.findById(id);
        if (pagoOpt.isPresent()) {
            Pago pago = pagoOpt.get();
            Factura factura = pago.getFactura();

            // ADR-008: los asientos contabilizados no se borran; el pago debe anularse
            if (asientoContableService.tieneAsientoContabilizadoPago(id)) {
                throw new IllegalStateException(
                    "No se puede eliminar: el pago tiene asientos contables contabilizados. Anúlelo en su lugar");
            }
            
            // Eliminar el pago
            pagoRepository.deleteById(id);
            log.info("Pago {} eliminado exitosamente", id);
            
            // Actualizar estado de la factura
            if (factura != null) {
                factura.actualizarEstadoPago();
                facturaRepository.save(factura);
                log.info("Estado de factura {} actualizado después de eliminar pago", factura.getIdFactura());
            }
        } else {
            log.warn("Pago con ID {} no encontrado para eliminar", id);
        }
    }
    
    @Override
    @Transactional(readOnly = true)
    public Boolean existsById(Long id) {
        return pagoRepository.existsById(id);
    }
    
    @Override
    @Transactional(readOnly = true)
    public long count() {
        return pagoRepository.count();
    }
    
    // ==================== OPERACIONES DE NEGOCIO ====================
    
    @Override
    @Transactional
    public Pago registrarPago(Pago pago) {
        log.info("Registrando nuevo pago - Cliente: {}, Factura: {}, Tipo: {}, Monto: {}, Método: {}",
            pago.getCliente() != null ? pago.getCliente().getIdCliente() : "N/A",
            pago.getFactura() != null ? pago.getFactura().getIdFactura() : "N/A",
            pago.getTipoPago(),
            pago.getMonto(), 
            pago.getMetodoPago());
        
        exigirNoEsDeSaldoFavor(pago);

        // Validar que el cliente exista
        if (pago.getCliente() == null || pago.getCliente().getIdCliente() == null) {
            throw new IllegalArgumentException("El cliente es obligatorio para registrar un pago");
        }
        
        Cliente cliente = clienteRepository.findById(pago.getCliente().getIdCliente())
            .orElseThrow(() -> new EntityNotFoundException(
                "Cliente no encontrado con ID: " + pago.getCliente().getIdCliente()));
        
        // Asignar el cliente completo al pago
        pago.setCliente(cliente);
        
        // Validar y asignar factura si existe (no obligatorio para adelantos)
        if (pago.getFactura() != null && pago.getFactura().getIdFactura() != null) {
            Factura factura = facturaRepository.findById(pago.getFactura().getIdFactura())
                .orElseThrow(() -> new EntityNotFoundException(
                    "Factura no encontrada con ID: " + pago.getFactura().getIdFactura()));
            
            if (factura.estaAnulada()) {
                throw new IllegalStateException("No se pueden registrar pagos sobre una factura anulada");
            }
            if (factura.estaAcreditadaTotalmente()) {
                throw new IllegalStateException(
                    "No se pueden registrar pagos sobre una factura acreditada totalmente por notas de crédito");
            }
            // ADR-037 §3: con una nota de crédito en trámite la factura no admite pagos (T-032)
            notaFacturaPrecondiciones.exigirSinNotaEnTramite(factura.getIdFactura(), "registrar un pago");

            // Asignar la factura completa al pago
            pago.setFactura(factura);
        }

        // Establecer fecha de pago si no está definida (el tipo de cambio depende de ella)
        if (pago.getFechaPago() == null) {
            pago.setFechaPago(LocalDateTime.now(clock));
        }

        // ADR-011: moneda, tipo de cambio y monto aplicado en la moneda de la factura
        aplicarMonedaYTipoCambio(pago);

        if (pago.getFactura() != null) {
            // Validar que el monto aplicado (en la moneda de la factura) no exceda el saldo pendiente
            BigDecimal saldoPendiente = pago.getFactura().calcularSaldoPendiente();
            if (pago.getMontoAplicado().compareTo(saldoPendiente) > 0) {
                throw new IllegalArgumentException(
                    String.format("El monto del pago (%.2f %s) excede el saldo pendiente (%.2f %s)",
                        pago.getMontoAplicado(), monedaFactura(pago.getFactura()).getCodigo(),
                        saldoPendiente, monedaFactura(pago.getFactura()).getCodigo()));
            }
        }
        
        // Validar que si el tipo de pago requiere factura, esté presente
        pago.validarFacturaRequerida();
        
        // Validar referencia si es obligatoria
        pago.validarReferencia();

        // ADR-018: cuenta bancaria de destino (obligatoria con TRANSFERENCIA, activa y en la moneda del pago)
        asignarCuentaBancariaDestino(pago);
        
        // Validar duplicidad de referencia
        if (pago.getReferenciaBancaria() != null && !pago.getReferenciaBancaria().trim().isEmpty()) {
            if (pagoRepository.existsByReferenciaBancaria(pago.getReferenciaBancaria())) {
                throw new IllegalArgumentException(
                    "Ya existe un pago con la referencia: " + pago.getReferenciaBancaria());
            }
        }
        
        // Generar número de pago automáticamente si no está definido (con la fecha propia del pago, ADR-060/ADR-092)
        if (pago.getNumeroPago() == null || pago.getNumeroPago().isEmpty()) {
            String numeroPago = numeroPagoGenerator.generarNumeroPago(pago.getFechaPago().toLocalDate());
            pago.setNumeroPago(numeroPago);
            log.debug("Número de pago generado: {}", numeroPago);
        } else {
            // Validar que no exista el número si fue proporcionado manualmente
            if (pagoRepository.existsByNumeroPago(pago.getNumeroPago())) {
                throw new IllegalArgumentException(
                    "Ya existe un pago con el número: " + pago.getNumeroPago());
            }
        }
        
        // Estado por defecto: CONFIRMADO
        if (pago.getEstado() == null) {
            pago.setEstado(EstadoPago.CONFIRMADO);
        }
        
        // Guardar el pago
        Pago pagoGuardado = pagoRepository.save(pago);
        log.info("Pago {} registrado exitosamente - ID: {}, Tipo: {}", 
            pagoGuardado.getNumeroPago(), pagoGuardado.getIdPago(), pagoGuardado.getTipoPago());

        // ADR-008: un pago creado directamente como CONFIRMADO (o CONCILIADO) se contabiliza
        // en la misma transacción. PENDIENTE no genera asiento hasta confirmarse.
        contabilizarSiCorresponde(pagoGuardado, null);
        
        // Actualizar estado de la factura (si tiene factura asignada)
        if (pagoGuardado.getFactura() != null) {
            Factura facturaActualizar = pagoGuardado.getFactura();
            facturaActualizar.actualizarEstadoPago();
            facturaRepository.save(facturaActualizar);
            log.info("Estado de factura {} actualizado a: {}", 
                facturaActualizar.getIdFactura(), facturaActualizar.getEstadoPago());
        }
        
        return pagoGuardado;
    }
    
    @Override
    @Transactional
    public Pago registrarPago(PagoDTO dto) {
        log.info("Registrando pago desde DTO - Cliente: {}, Factura: {}", dto.getIdCliente(), dto.getIdFactura());

        Pago pago = pagoMapper.toEntity(dto);

        // Resolve Cliente (mandatory)
        Cliente cliente = clienteRepository.findById(dto.getIdCliente())
            .orElseThrow(() -> new IllegalArgumentException("Cliente no encontrado con ID: " + dto.getIdCliente()));
        pago.setCliente(cliente);

        // Resolve Factura (optional — null idFactura means advance payment)
        if (dto.getIdFactura() != null) {
            Factura factura = facturaRepository.findById(dto.getIdFactura())
                .orElseThrow(() -> new IllegalArgumentException("Factura no encontrada con ID: " + dto.getIdFactura()));
            pago.setFactura(factura);
        }

        return registrarPago(pago);
    }

    @Override
    @Transactional
    public Pago confirmarPago(Long idPago) {
        log.info("Confirmando pago con ID: {}", idPago);
        
        Pago pago = pagoRepository.findById(idPago)
            .orElseThrow(() -> new IllegalArgumentException("Pago no encontrado con ID: " + idPago));
        
        if (pago.getEstado() == EstadoPago.CONFIRMADO) {
            log.warn("El pago {} ya está confirmado", idPago);
            return pago;
        }
        
        if (pago.getFactura() != null) {
            notaFacturaPrecondiciones.exigirSinNotaEnTramite(pago.getFactura().getIdFactura(), "confirmar el pago");
        }

        EstadoPago estadoAnterior = pago.getEstado();
        pago.setEstado(EstadoPago.CONFIRMADO);
        Pago pagoConfirmado = pagoRepository.save(pago);

        // ADR-008: el asiento de cobro se genera cuando el pago pasa a CONFIRMADO
        contabilizarSiCorresponde(pagoConfirmado, estadoAnterior);
        
        // Actualizar estado de la factura
        Factura factura = pago.getFactura();
        if (factura != null) {
            factura.actualizarEstadoPago();
            facturaRepository.save(factura);
        }
        
        log.info("Pago {} confirmado exitosamente", idPago);
        return pagoConfirmado;
    }
    
    @Override
    @Transactional
    public Pago conciliarPago(Long idPago) {
        log.info("Conciliando pago con ID: {}", idPago);
        
        Pago pago = pagoRepository.findById(idPago)
            .orElseThrow(() -> new IllegalArgumentException("Pago no encontrado con ID: " + idPago));
        
        exigirNoEsDeSaldoFavor(pago);

        if (pago.getEstado() == EstadoPago.CONCILIADO) {
            log.warn("El pago {} ya está conciliado", idPago);
            return pago;
        }
        
        if (pago.getEstado() == EstadoPago.RECHAZADO) {
            throw new IllegalStateException("No se puede conciliar un pago rechazado");
        }
        
        if (pago.getFactura() != null) {
            notaFacturaPrecondiciones.exigirSinNotaEnTramite(pago.getFactura().getIdFactura(), "conciliar el pago");
        }

        EstadoPago estadoAnterior = pago.getEstado();
        pago.conciliar();
        Pago pagoConciliado = pagoRepository.save(pago);

        // ADR-008: conciliar un pago ya contabilizado (CONFIRMADO) no genera un segundo asiento;
        // solo se contabiliza si llega a CONCILIADO sin haber pasado por CONFIRMADO
        contabilizarSiCorresponde(pagoConciliado, estadoAnterior);
        
        // Actualizar estado de la factura
        Factura factura = pago.getFactura();
        if (factura != null) {
            factura.actualizarEstadoPago();
            facturaRepository.save(factura);
        }
        
        log.info("Pago {} conciliado exitosamente en: {}", idPago, pago.getFechaConciliacion());
        return pagoConciliado;
    }
    
    @Override
    @Transactional
    public Pago rechazarPago(Long idPago, String motivo) {
        log.info("Rechazando pago con ID: {} - Motivo: {}", idPago, motivo);
        
        Pago pago = pagoRepository.findById(idPago)
            .orElseThrow(() -> new IllegalArgumentException("Pago no encontrado con ID: " + idPago));
        
        exigirNoEsDeSaldoFavor(pago);

        if (pago.getEstado() == EstadoPago.CONCILIADO) {
            throw new IllegalStateException("No se puede rechazar un pago ya conciliado");
        }
        
        pago.rechazar(motivo);
        Pago pagoRechazado = pagoRepository.save(pago);

        // ADR-008: si el pago rechazado ya estaba contabilizado, se revierte su asiento de cobro
        asientoContableService.revertirAsientoPago(pagoRechazado,
            "Rechazo de pago " + pago.getNumeroPago() + ": " + motivo);
        
        // Actualizar estado de la factura
        Factura factura = pago.getFactura();
        if (factura != null) {
            factura.actualizarEstadoPago();
            facturaRepository.save(factura);
        }
        
        log.warn("Pago {} rechazado - Motivo: {}", idPago, motivo);
        return pagoRechazado;
    }
    
    @Override
    @Transactional
    public Pago anularPago(Long idPago, String motivo, Integer usuarioId) {
        return anular(idPago, motivo, usuarioId, false);
    }

    @Override
    @Transactional
    public Pago anularPagoDeSaldoFavor(Long idPago, String motivo, Integer usuarioId) {
        return anular(idPago, motivo, usuarioId, true);
    }

    private Pago anular(Long idPago, String motivo, Integer usuarioId, boolean desdeSaldoFavor) {
        log.info("Anulando pago con ID: {} - Motivo: {} - Usuario: {}", idPago, motivo, usuarioId);
        
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IllegalArgumentException("El motivo de anulación es obligatorio");
        }
        
        if (usuarioId == null) {
            throw new IllegalArgumentException("El ID del usuario es obligatorio para anular");
        }
        
        Pago pago = pagoRepository.findById(idPago)
            .orElseThrow(() -> new EntityNotFoundException("Pago no encontrado con ID: " + idPago));
        
        if (!desdeSaldoFavor) {
            exigirNoEsDeSaldoFavor(pago);
        }

        if (pago.getEstado() == EstadoPago.ANULADO) {
            log.warn("El pago {} ya está anulado", idPago);
            return pago;
        }
        
        if (pago.getEstado() == EstadoPago.CONCILIADO) {
            throw new IllegalStateException("No se puede anular un pago ya conciliado. Primero debe desconciliarse.");
        }
        
        // Usar método de negocio del modelo
        pago.anular(motivo, usuarioId);
        Pago pagoAnulado = pagoRepository.save(pago);

        // ADR-008: el asiento de cobro no se edita ni se borra; se revierte con líneas espejo
        asientoContableService.revertirAsientoPago(pagoAnulado,
            "Anulación de pago " + pago.getNumeroPago() + ": " + motivo);
        
        // Actualizar estado de la factura si tiene factura asignada
        Factura factura = pago.getFactura();
        if (factura != null) {
            factura.actualizarEstadoPago();
            facturaRepository.save(factura);
            log.info("Estado de factura {} actualizado después de anular pago", factura.getIdFactura());
        }
        
        log.warn("Pago {} ({}) anulado por usuario {} - Motivo: {}", 
            idPago, pago.getNumeroPago(), usuarioId, motivo);
        return pagoAnulado;
    }
    
    @Override
    @Transactional
    public List<Pago> conciliarPagosLote(List<Long> idsPagos) {
        log.info("Conciliando {} pagos en lote", idsPagos.size());
        
        return idsPagos.stream()
            .map(this::conciliarPago)
            .collect(Collectors.toList());
    }
    
    /**
     * Completa moneda, tipo de cambio y monto aplicado del pago (ADR-011).
     * <ul>
     *   <li>moneda null → moneda de la factura, o CRC si es un adelanto sin factura.</li>
     *   <li>tipoCambio null → tasa de venta de la moneda extranjera involucrada en la fecha del pago
     *       (1 si todo es CRC). Un valor indicado por el usuario se respeta.</li>
     *   <li>montoAplicado: monto expresado en la moneda de la factura (= monto en adelantos).</li>
     * </ul>
     *
     * @throws IllegalArgumentException si pago y factura están en monedas extranjeras distintas,
     *                                  o no hay tipo de cambio registrado para sugerir
     */
    private void aplicarMonedaYTipoCambio(Pago pago) {
        Factura factura = pago.getFactura();
        MonedaFE monedaDocumento = factura != null ? monedaFactura(factura) : null;
        if (pago.getMoneda() == null) {
            pago.setMoneda(monedaDocumento != null ? monedaDocumento : MonedaFE.CRC);
        }
        // Un adelanto se registra en su propia moneda: el "documento" es el propio pago
        MonedaFE referencia = monedaDocumento != null ? monedaDocumento : pago.getMoneda();
        BigDecimal tipoCambio = tipoCambioService.resolverTipoCambioOperacion(
            pago.getMoneda(), referencia, pago.getTipoCambio(), pago.getFechaPago().toLocalDate());
        pago.setTipoCambio(tipoCambio);
        pago.setMontoAplicado(ConversionMoneda.montoAplicado(pago.getMonto(), pago.getMoneda(), referencia, tipoCambio));
    }

    /**
     * Cuenta bancaria de destino del cobro (ADR-018). Con TRANSFERENCIA es obligatoria y debe estar
     * activa y en la moneda del pago; con los demás métodos se ignora (queda null), porque el asiento
     * usa la clave COBRO_CAJA_&lt;método&gt;.
     *
     * @throws IllegalArgumentException si falta, no existe, está inactiva o su moneda no es la del pago
     */
    private void asignarCuentaBancariaDestino(Pago pago) {
        if (pago.getMetodoPago() == null || !pago.getMetodoPago().requiereCuentaBancaria()) {
            pago.setCuentaBancariaDestino(null);
            return;
        }
        Integer idCuenta = pago.getCuentaBancariaDestino() != null
            ? pago.getCuentaBancariaDestino().getIdCuentaBancaria() : null;
        CuentaBancaria destino = cuentaBancariaService.resolverParaPago(idCuenta, pago.getMoneda(),
            "El cobro por " + pago.getMetodoPago().getDescripcion()
                + " requiere la cuenta bancaria de destino");
        pago.setCuentaBancariaDestino(destino);
    }

    private static MonedaFE monedaFactura(Factura factura) {
        return ConversionMoneda.oCrc(factura.getMonedaFE());
    }

    /** Mensaje cuando se intenta tratar como cobro un pago por saldo a favor (T-048). */
    static final String MENSAJE_PAGO_SALDO_FAVOR = "Un pago por saldo a favor no se registra, concilia, rechaza ni anula "
        + "desde los pagos: se aplica y se reversa desde el saldo a favor del cliente";

    /**
     * Un pago NOTA_CREDITO nace y muere con la aplicación de un saldo a favor (SaldoFavorService): no es dinero y su
     * asiento, el saldo vivo y la reversión van juntos. Cambiarlo por aquí dejaría el pasivo y el saldo descuadrados.
     */
    private static void exigirNoEsDeSaldoFavor(Pago pago) {
        if (pago.getTipoPago() == TipoPago.NOTA_CREDITO) {
            throw new IllegalStateException(MENSAJE_PAGO_SALDO_FAVOR);
        }
    }

    /**
     * Genera el asiento de cobro cuando el pago pasa de un estado no válido
     * (nuevo, PENDIENTE, RECHAZADO o ANULADO) a uno válido (CONFIRMADO o CONCILIADO)
     * y todavía no tiene un asiento de cobro vigente (ADR-008, regla 3).
     *
     * @param pago           Pago ya persistido con su nuevo estado
     * @param estadoAnterior Estado previo, o null si el pago se acaba de registrar
     */
    private void contabilizarSiCorresponde(Pago pago, EstadoPago estadoAnterior) {
        boolean eraValido = estadoAnterior != null && estadoAnterior.esValido();
        if (!pago.esValido() || eraValido) {
            return;
        }
        if (asientoContableService.tieneAsientoPagoVigente(pago)) {
            log.debug("El pago {} ya tiene asiento de cobro vigente — no se duplica", pago.getNumeroPago());
            return;
        }
        asientoContableService.generarAsientoPago(pago);
    }

    // ==================== CONSULTAS POR FACTURA ====================
    
    @Override
    @Transactional(readOnly = true)
    public List<Pago> findByFacturaId(Integer idFactura) {
        log.debug("Buscando pagos de la factura: {}", idFactura);
        return pagoRepository.findByFacturaId(idFactura);
    }
    
    @Override
    @Transactional(readOnly = true)
    public List<Pago> findPagosValidosByFacturaId(Integer idFactura) {
        log.debug("Buscando pagos válidos de la factura: {}", idFactura);
        return pagoRepository.findPagosValidosByFacturaId(idFactura);
    }
    
    @Override
    @Transactional(readOnly = true)
    public BigDecimal calcularTotalPagadoPorFactura(Integer idFactura) {
        log.debug("Calculando total pagado de la factura: {}", idFactura);
        return pagoRepository.calcularTotalPagadoPorFactura(idFactura);
    }
    
    // ==================== CONSULTAS POR CRITERIOS ====================
    
    @Override
    @Transactional(readOnly = true)
    public List<Pago> findByMetodoPago(MetodoPago metodoPago) {
        log.debug("Buscando pagos por método: {}", metodoPago);
        return pagoRepository.findByMetodoPago(metodoPago);
    }
    
    @Override
    @Transactional(readOnly = true)
    public List<Pago> findByEstado(EstadoPago estado) {
        log.debug("Buscando pagos por estado: {}", estado);
        return pagoRepository.findByEstado(estado);
    }
    
    @Override
    @Transactional(readOnly = true)
    public List<Pago> findPagosPendientesConciliacion() {
        log.debug("Buscando pagos pendientes de conciliación");
        return pagoRepository.findPagosPendientesConciliacion();
    }
    
    @Override
    @Transactional(readOnly = true)
    public List<Pago> findByFechaPagoBetween(LocalDateTime fechaInicio, LocalDateTime fechaFin) {
        log.debug("Buscando pagos entre {} y {}", fechaInicio, fechaFin);
        return pagoRepository.findByFechaPagoBetween(fechaInicio, fechaFin);
    }
    
    @Override
    @Transactional(readOnly = true)
    public Optional<Pago> findByReferencia(String referencia) {
        log.debug("Buscando pago por referencia: {}", referencia);
        return pagoRepository.findByReferenciaBancaria(referencia);
    }
    
    @Override
    @Transactional(readOnly = true)
    public boolean existsByReferencia(String referencia) {
        return pagoRepository.existsByReferenciaBancaria(referencia);
    }
    
    @Override
    @Transactional(readOnly = true)
    public Optional<Pago> findByNumeroPago(String numeroPago) {
        log.debug("Buscando pago por número: {}", numeroPago);
        return pagoRepository.findByNumeroPago(numeroPago);
    }
    
    @Override
    @Transactional(readOnly = true)
    public List<Pago> findByClienteId(Integer idCliente) {
        log.debug("Buscando pagos del cliente: {}", idCliente);
        return pagoRepository.findByClienteId(idCliente);
    }
    
    // ==================== REPORTES Y ESTADÍSTICAS ====================
    
    @Override
    @Transactional(readOnly = true)
    public BigDecimal sumIngresosDiaActual() {
        log.debug("Calculando ingresos del día actual");
        LocalDate hoy = LocalDate.now(clock);
        return sumarEnCrc(pagoRepository.findValidosByFechaPagoRango(
            hoy.atStartOfDay(), hoy.plusDays(1).atStartOfDay()));
    }
    
    @Override
    @Transactional(readOnly = true)
    public List<Pago> findPagosDelDia() {
        log.debug("Obteniendo pagos del día actual");
        LocalDate hoy = LocalDate.now(clock);
        return pagoRepository.findPagosDelDia(hoy.atStartOfDay(), hoy.plusDays(1).atStartOfDay());
    }
    
    @Override
    @Transactional(readOnly = true)
    public long countPagosDelDia() {
        log.debug("Contando pagos del día actual");
        LocalDate hoy = LocalDate.now(clock);
        return pagoRepository.countPagosDelDia(hoy.atStartOfDay(), hoy.plusDays(1).atStartOfDay());
    }
    
    @Override
    @Transactional(readOnly = true)
    public BigDecimal sumByMetodoPagoAndFecha(MetodoPago metodoPago, 
                                              LocalDateTime fechaInicio, 
                                              LocalDateTime fechaFin) {
        log.debug("Calculando total de pagos por método {} entre {} y {}", 
            metodoPago, fechaInicio, fechaFin);
        // fechaFin inclusive (contrato del servicio) → límite superior exclusivo para la consulta
        return sumarEnCrc(pagoRepository.findValidosByFechaPagoRango(fechaInicio, fechaFin.plusNanos(1)).stream()
            .filter(p -> p.getMetodoPago() == metodoPago)
            .toList());
    }

    /**
     * Suma pagos en CRC (ADR-011): cada pago aporta {@link Pago#getMontoEnCrc()}, nunca su monto
     * nominal, para no mezclar monedas en totales de caja e ingresos.
     */
    private static BigDecimal sumarEnCrc(List<Pago> pagos) {
        return pagos.stream()
            .map(Pago::getMontoEnCrc)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
    
    @Override
    @Transactional(readOnly = true)
    public long countByMetodoPagoAndFecha(MetodoPago metodoPago,
                                          LocalDateTime fechaInicio,
                                          LocalDateTime fechaFin) {
        log.debug("Contando pagos por método {} entre {} y {}",
            metodoPago, fechaInicio, fechaFin);
        return pagoRepository.countByMetodoPagoAndFecha(metodoPago, fechaInicio, fechaFin);
    }

    @Override
    @Transactional(readOnly = true)
    public ReporteCajaDTO buildReporteCaja(LocalDate fecha) {
        log.info("Building cash report for date: {}", fecha);

        LocalDateTime inicio = fecha.atStartOfDay();
        LocalDateTime fin = fecha.atTime(23, 59, 59);

        // Una sola consulta de pagos válidos del día; los totales por método se acumulan en CRC
        // (ADR-011: pagos en moneda extranjera se convierten con su propio tipo de cambio).
        Map<MetodoPago, List<Pago>> porMetodo = pagoRepository
            .findValidosByFechaPagoRango(inicio, fecha.plusDays(1).atStartOfDay()).stream()
            .filter(p -> p.getMetodoPago() != null)
            .collect(Collectors.groupingBy(Pago::getMetodoPago));

        ReporteCajaDTO reporte = ReporteCajaDTO.builder()
            .fecha(fecha)
            .fechaGeneracion(LocalDateTime.now())
            .build();

        for (Map.Entry<MetodoPago, List<Pago>> entry : porMetodo.entrySet()) {
            MetodoPago metodo = entry.getKey();
            BigDecimal total = sumarEnCrc(entry.getValue());
            Long cantidad = (long) entry.getValue().size();
            switch (metodo) {
                case EFECTIVO      -> { reporte.setTotalEfectivo(total);      reporte.setCantidadEfectivo(cantidad); }
                case TARJETA       -> { reporte.setTotalTarjeta(total);       reporte.setCantidadTarjeta(cantidad); }
                case CHEQUE        -> { reporte.setTotalCheque(total);        reporte.setCantidadCheque(cantidad); }
                case TRANSFERENCIA -> { reporte.setTotalTransferencia(total); reporte.setCantidadTransferencia(cantidad); }
                case RECAUDADO     -> { reporte.setTotalRecaudado(total);     reporte.setCantidadRecaudado(cantidad); }
                case OTROS         -> { reporte.setTotalOtros(total);         reporte.setCantidadOtros(cantidad); }
            }
        }

        // pagosDetalle: all payments in range regardless of estado (pre-existing behavior), except NOTA_CREDITO
        // applications (T-048: not money received; the repository query excludes them like the totals do)
        List<PagoDTO> detalle = pagoMapper.toDTOList(findByFechaPagoBetween(inicio, fin));
        reporte.setPagosDetalle(detalle);
        reporte.calcularTotales();

        return reporte;
    }

    @Override
    @Transactional(readOnly = true)
    public EstadoCuentaClienteDTO buildEstadoCuenta(Integer idCliente) {
        log.info("Building account statement for client: {}", idCliente);

        Cliente cliente = clienteRepository.findById(idCliente)
            .orElseThrow(() -> new EntityNotFoundException("Cliente no encontrado con ID: " + idCliente));

        List<Factura> facturaEntities = facturaRepository.findByClienteId(idCliente)
            .orElse(Collections.emptyList());

        List<FacturaDetalleDTO> facturas = facturaEntities.stream()
            .map(facturaMapper::toDetalleDTO)
            .collect(Collectors.toList());

        List<PagoDTO> pagos = pagoMapper.toDTOList(findByClienteId(idCliente));

        // T-047: una factura anulada no suma al facturado ni al saldo (coherente con calcularSaldoPendiente)
        BigDecimal totalFacturado = facturaEntities.stream()
            .filter(f -> !f.estaAnulada())
            .map(f -> f.getTotal() != null ? f.getTotal() : BigDecimal.ZERO)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Only CONFIRMADO and CONCILIADO payments count toward the paid total
        BigDecimal totalPagado = pagos.stream()
            .filter(PagoDTO::esValido)
            // ADR-011: lo aplicado a la factura está en su moneda (montoAplicado)
            .map(p -> p.getMontoAplicado() != null ? p.getMontoAplicado()
                : (p.getMonto() != null ? p.getMonto() : BigDecimal.ZERO))
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        // T-047: las notas de crédito parciales APLICADAS bajan el saldo (una factura anulada no suma)
        BigDecimal totalAcreditado = facturaEntities.stream()
            .filter(f -> !f.estaAnulada())
            .map(Factura::calcularTotalAcreditado)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        // T-048: el saldo suma el de cada factura (nunca negativo: una nota que excede lo que queda por cobrar pasa el
        // excedente a un saldo a favor, que se muestra aparte) menos los adelantos sin factura
        BigDecimal pagadoSinFactura = pagos.stream()
            .filter(PagoDTO::esValido)
            .filter(p -> p.getIdFactura() == null)
            .map(p -> p.getMontoAplicado() != null ? p.getMontoAplicado()
                : (p.getMonto() != null ? p.getMonto() : BigDecimal.ZERO))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal saldoPendiente = facturaEntities.stream()
            .map(Factura::calcularSaldoPendiente)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .subtract(pagadoSinFactura);

        int facturasPendientes = (int) facturaEntities.stream()
            .filter(f -> !f.estaAnulada() && !f.estaAcreditadaTotalmente())
            .filter(f -> f.getEstadoPago() != null && f.getEstadoPago().tieneSaldoPendiente())
            .count();

        return EstadoCuentaClienteDTO.builder()
            .idCliente(cliente.getIdCliente())
            .nombreCliente(cliente.getNombre())
            .identificacion(cliente.getIdentificacion())
            .email(cliente.getEmail())
            .telefono(cliente.getTelefono())
            .totalFacturado(totalFacturado)
            .totalPagado(totalPagado)
            .totalAcreditado(totalAcreditado)
            .saldoPendiente(saldoPendiente)
            .totalFacturas(facturaEntities.size())
            .facturasPendientes(facturasPendientes)
            .facturas(facturas)
            .pagos(pagos)
            .build();
    }
}
