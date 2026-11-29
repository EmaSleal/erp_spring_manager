package api.astro.whats_orders_manager.modules.proveedores.service.impl;

import api.astro.whats_orders_manager.modules.configuracion.model.CuentaBancaria;
import api.astro.whats_orders_manager.modules.configuracion.service.CuentaBancariaService;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.enums.PoliticaPeriodoCerrado;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaPorPagarRepository;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
import api.astro.whats_orders_manager.modules.contabilidad.service.CuentaPorPagarService;
import api.astro.whats_orders_manager.modules.facturacion.electronica.enums.MonedaFE;
import api.astro.whats_orders_manager.modules.facturacion.service.TipoCambioService;
import api.astro.whats_orders_manager.modules.facturacion.util.ConversionMoneda;
import api.astro.whats_orders_manager.modules.proveedores.dto.PagoProveedorDTO;
import api.astro.whats_orders_manager.modules.proveedores.dto.PagoProveedorVistaDTO;
import api.astro.whats_orders_manager.modules.proveedores.enums.EstadoPagoProveedor;
import api.astro.whats_orders_manager.modules.proveedores.model.PagoProveedor;
import api.astro.whats_orders_manager.modules.proveedores.repository.PagoProveedorRepository;
import api.astro.whats_orders_manager.modules.proveedores.service.PagoProveedorService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

@Slf4j
@Service
@RequiredArgsConstructor
public class PagoProveedorServiceImpl implements PagoProveedorService {

    private final PagoProveedorRepository pagoRepository;
    private final CuentaPorPagarRepository cuentaRepository;
    private final CuentaPorPagarService cuentaService;
    private final AsientoContableService asientoService;
    private final TipoCambioService tipoCambioService;
    private final CuentaBancariaService cuentaBancariaService;

    @Override
    @Transactional
    public PagoProveedor registrarPago(PagoProveedorDTO dto, Usuario usuario) {
        return registrarPagoInterno(dto, usuario, null, PoliticaPeriodoCerrado.RECHAZAR);
    }

    @Override
    @Transactional
    public PagoProveedor registrarPagoCompraContado(PagoProveedorDTO dto, LocalDate fechaContableAsiento, Usuario usuario) {
        return registrarPagoInterno(dto, usuario, fechaContableAsiento, PoliticaPeriodoCerrado.CORRER_A_PRIMER_ABIERTO);
    }

    private PagoProveedor registrarPagoInterno(PagoProveedorDTO dto, Usuario usuario,
                                               LocalDate fechaContableAsiento, PoliticaPeriodoCerrado politicaPeriodo) {
        // T-052: bloqueo proveedor → CxP antes de revisar estado y saldo (no se cuela un pago durante una anulación)
        CuentaPorPagar cuenta = cuentaService.bloquear(dto.getCuentaPorPagarId());

        if (cuenta.getEstado() == EstadoCuentaPorPagar.PAGADA
            || cuenta.getEstado() == EstadoCuentaPorPagar.ANULADA) {
            throw new IllegalStateException("La cuenta por pagar ya está " + cuenta.getEstado());
        }

        if (dto.getMonto() == null || dto.getMonto().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("El monto del pago debe ser mayor a 0");
        }
        if (dto.getMetodoPago() == null) {
            throw new IllegalArgumentException("El método de pago es obligatorio");
        }

        // ADR-011: moneda y tipo de cambio propios; montoAplicado en la moneda de la CxP
        LocalDate fecha = dto.getFecha() != null ? dto.getFecha() : LocalDate.now();
        MonedaFE monedaCuenta = ConversionMoneda.oCrc(cuenta.getMoneda());
        MonedaFE monedaPago = dto.getMoneda() != null ? dto.getMoneda() : monedaCuenta;
        BigDecimal tipoCambio = tipoCambioService.resolverTipoCambioOperacion(
            monedaPago, monedaCuenta, dto.getTipoCambio(), fecha);
        BigDecimal montoAplicado = ConversionMoneda.montoAplicado(dto.getMonto(), monedaPago, monedaCuenta, tipoCambio);

        if (montoAplicado.compareTo(cuenta.getSaldoPendiente()) > 0) {
            throw new IllegalArgumentException(
                "El monto del pago (" + montoAplicado + " " + monedaCuenta.getCodigo()
                    + ") supera el saldo pendiente (" + cuenta.getSaldoPendiente() + " " + monedaCuenta.getCodigo() + ")");
        }

        // ADR-018: cuenta bancaria de origen para medios bancarios (activa y en la moneda del pago)
        CuentaBancaria origen = null;
        if (dto.getMetodoPago().requiereCuentaBancaria()) {
            origen = cuentaBancariaService.resolverParaPago(dto.getIdCuentaBancariaOrigen(), monedaPago,
                "El pago a proveedor por " + dto.getMetodoPago() + " requiere la cuenta bancaria de origen");
        }

        PagoProveedor pago = PagoProveedor.builder()
            .numero(generarNumero())
            .cuentaPorPagar(cuenta)
            .monto(dto.getMonto())
            .moneda(monedaPago)
            .tipoCambio(tipoCambio)
            .montoAplicado(montoAplicado)
            .metodoPago(dto.getMetodoPago())
            .cuentaBancariaOrigen(origen)
            .referencia(dto.getReferencia())
            .fecha(fecha)
            .notas(dto.getNotas())
            .registradoPor(usuario)
            .estado(EstadoPagoProveedor.CONFIRMADO)
            .build();

        PagoProveedor guardado = pagoRepository.save(pago);
        cuentaService.aplicarPago(cuenta, montoAplicado);
        if (politicaPeriodo == PoliticaPeriodoCerrado.CORRER_A_PRIMER_ABIERTO) {
            asientoService.generarAsientoPagoProveedor(guardado, fechaContableAsiento, PoliticaPeriodoCerrado.CORRER_A_PRIMER_ABIERTO);
        } else {
            asientoService.generarAsientoPagoProveedor(guardado);
        }

        log.info("Pago {} de {} {} registrado para CPP {} por {}",
            guardado.getNumero(), dto.getMonto(), monedaPago, cuenta.getNumero(), usuario.getNombre());
        return guardado;
    }

    @Override
    @Transactional
    public void anularPago(Long pagoId, Usuario usuario) {
        // T-053: bloqueo proveedor → CxP → pago y solo entonces se lee el estado del pago. El id de la CxP sale de una
        // proyección: cargar el pago antes del bloqueo dejaría en el contexto de persistencia un estado ya vencido.
        Long cuentaId = pagoRepository.findCuentaPorPagarId(pagoId)
            .orElseThrow(() -> new NoSuchElementException("Pago no encontrado: " + pagoId));
        CuentaPorPagar cuenta = cuentaService.bloquear(cuentaId);
        PagoProveedor pago = pagoRepository.findByIdForUpdate(pagoId)
            .orElseThrow(() -> new NoSuchElementException("Pago no encontrado: " + pagoId));

        if (pago.getEstado() == EstadoPagoProveedor.ANULADO) {
            throw new IllegalStateException(MSG_PAGO_YA_ANULADO);
        }
        if (cuenta.getEstado() == EstadoCuentaPorPagar.ANULADA) {
            throw new IllegalStateException("La cuenta por pagar está anulada");
        }

        pago.setEstado(EstadoPagoProveedor.ANULADO);
        pagoRepository.save(pago);
        // ADR-011: se restituye el saldo en la moneda de la CxP (montoAplicado)
        cuentaService.revertirPago(cuenta, pago.getMontoAplicado() != null ? pago.getMontoAplicado() : pago.getMonto());
        // ADR-008 regla 4: el asiento del pago no se edita ni se borra; se revierte con líneas espejo
        asientoService.revertirAsientoPagoProveedor(pago,
            "Anulación de pago a proveedor " + pago.getNumero()
                + (usuario != null && usuario.getNombre() != null ? " por " + usuario.getNombre() : ""));

        log.info("Pago {} anulado por {}", pago.getNumero(), usuario != null ? usuario.getNombre() : "N/A");
    }

    @Override
    @Transactional(readOnly = true)
    public PagoProveedor findById(Long id) {
        return pagoRepository.findById(id)
            .orElseThrow(() -> new NoSuchElementException("Pago no encontrado: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<PagoProveedor> findByCuenta(Long cuentaId) {
        CuentaPorPagar cuenta = cuentaRepository.findById(cuentaId)
            .orElseThrow(() -> new NoSuchElementException("Cuenta por pagar no encontrada: " + cuentaId));
        return pagoRepository.findByCuentaPorPagarOrderByFechaDesc(cuenta);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PagoProveedor> findByPeriodo(LocalDate desde, LocalDate hasta) {
        return pagoRepository.findByFechaBetweenOrderByFechaDesc(desde, hasta);
    }

    @Override
    @Transactional(readOnly = true)
    public List<PagoProveedorVistaDTO> findByCuentaVista(Long cuentaId) {
        return findByCuenta(cuentaId).stream().map(PagoProveedorVistaDTO::de).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PagoProveedorVistaDTO> findByPeriodoVista(LocalDate desde, LocalDate hasta) {
        return findByPeriodo(desde, hasta).stream().map(PagoProveedorVistaDTO::de).toList();
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private synchronized String generarNumero() {
        int anio = LocalDateTime.now().getYear();
        Integer ultimo = pagoRepository.findUltimoConsecutivo(anio);
        int siguiente = (ultimo == null ? 0 : ultimo) + 1;
        return String.format("PP-%d-%05d", anio, siguiente);
    }
}
