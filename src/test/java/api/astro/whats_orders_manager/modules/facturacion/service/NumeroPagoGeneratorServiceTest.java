package api.astro.whats_orders_manager.modules.facturacion.service;

import api.astro.whats_orders_manager.modules.cliente.model.Cliente;
import api.astro.whats_orders_manager.modules.cliente.repository.ClienteRepository;
import api.astro.whats_orders_manager.modules.configuracion.service.CuentaBancariaService;
import api.astro.whats_orders_manager.modules.contabilidad.service.AsientoContableService;
import api.astro.whats_orders_manager.modules.facturacion.dto.mapper.FacturaMapper;
import api.astro.whats_orders_manager.modules.facturacion.dto.mapper.PagoMapper;
import api.astro.whats_orders_manager.modules.facturacion.enums.EstadoPago;
import api.astro.whats_orders_manager.modules.facturacion.enums.MetodoPago;
import api.astro.whats_orders_manager.modules.facturacion.enums.TipoPago;
import api.astro.whats_orders_manager.modules.facturacion.model.Pago;
import api.astro.whats_orders_manager.modules.facturacion.repository.FacturaRepository;
import api.astro.whats_orders_manager.modules.facturacion.repository.NotaFacturaRepository;
import api.astro.whats_orders_manager.modules.facturacion.repository.PagoRepository;
import api.astro.whats_orders_manager.modules.facturacion.repository.TipoCambioRepository;
import api.astro.whats_orders_manager.modules.facturacion.service.impl.PagoServiceImpl;
import api.astro.whats_orders_manager.shared.secuencia.NumeracionDocumentos;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T-077 criterio 6 (ADR-060, ADR-092): NumeroPagoGeneratorService usa el Clock inyectado en America/Costa_Rica
 * (no LocalDate.now()) y PagoServiceImpl genera el número con la fecha propia del pago.
 */
@DisplayName("T-077 — NumeroPagoGeneratorService: fecha del pago y Clock en America/Costa_Rica")
class NumeroPagoGeneratorServiceTest {

    private static final ZoneId COSTA_RICA = ZoneId.of("America/Costa_Rica");

    @Test
    @DisplayName("cruce de medianoche en Costa Rica (23:59 vs 00:01): usa el Clock inyectado y no UTC/sistema")
    void cruceDeDiaConClockFijo() {
        NumeracionDocumentos numeracion = NumeracionDocumentos.enMemoria();

        // 2026-12-31 23:59:00 en Costa Rica = 2027-01-01 05:59:00Z en UTC
        Clock antesDeMedianoche = Clock.fixed(Instant.parse("2027-01-01T05:59:00Z"), COSTA_RICA);
        NumeroPagoGeneratorService generadorAntes = new NumeroPagoGeneratorService(numeracion, antesDeMedianoche);
        assertThat(generadorAntes.generarNumeroPago()).isEqualTo("PAG-20261231-0001");
        assertThat(generadorAntes.generarNumeroPago()).isEqualTo("PAG-20261231-0002");

        // 2027-01-01 00:01:00 en Costa Rica = 2027-01-01 06:01:00Z en UTC
        Clock despuesDeMedianoche = Clock.fixed(Instant.parse("2027-01-01T06:01:00Z"), COSTA_RICA);
        NumeroPagoGeneratorService generadorDespues = new NumeroPagoGeneratorService(numeracion, despuesDeMedianoche);
        assertThat(generadorDespues.generarNumeroPago()).isEqualTo("PAG-20270101-0001");
    }

    @Test
    @DisplayName("fecha explícita distinta al Clock: usa la fecha del pago (y null cae al Clock)")
    void fechaExplicitaDistintaAlClock() {
        Clock clock = Clock.fixed(Instant.parse("2027-01-01T05:59:00Z"), COSTA_RICA); // 2026-12-31 CR
        NumeroPagoGeneratorService generador = new NumeroPagoGeneratorService(NumeracionDocumentos.enMemoria(), clock);

        assertThat(generador.generarNumeroPago(LocalDate.of(2026, 11, 15))).isEqualTo("PAG-20261115-0001");
        assertThat(generador.generarNumeroPago(null)).isEqualTo("PAG-20261231-0001");
    }

    @Test
    @DisplayName("PagoServiceImpl.registrarPago pasa pago.getFechaPago().toLocalDate() al generador")
    void pagoServiceUsaFechaPropiaDelPago() {
        Clock clock = Clock.fixed(Instant.parse("2027-01-01T05:59:00Z"), COSTA_RICA); // 2026-12-31 CR
        NumeroPagoGeneratorService generador = new NumeroPagoGeneratorService(NumeracionDocumentos.enMemoria(), clock);

        PagoRepository pagoRepo = mock(PagoRepository.class);
        ClienteRepository clienteRepo = mock(ClienteRepository.class);
        Cliente cliente = new Cliente();
        cliente.setIdCliente(1);
        cliente.setNombre("Cliente Prueba");
        when(clienteRepo.findById(1)).thenReturn(Optional.of(cliente));
        when(pagoRepo.save(any(Pago.class))).thenAnswer(inv -> {
            Pago p = inv.getArgument(0);
            p.setIdPago(1L);
            return p;
        });

        PagoServiceImpl pagoService = new PagoServiceImpl();
        ReflectionTestUtils.setField(pagoService, "pagoRepository", pagoRepo);
        ReflectionTestUtils.setField(pagoService, "clienteRepository", clienteRepo);
        ReflectionTestUtils.setField(pagoService, "facturaRepository", mock(FacturaRepository.class));
        ReflectionTestUtils.setField(pagoService, "numeroPagoGenerator", generador);
        ReflectionTestUtils.setField(pagoService, "pagoMapper", mock(PagoMapper.class));
        ReflectionTestUtils.setField(pagoService, "facturaMapper", mock(FacturaMapper.class));
        ReflectionTestUtils.setField(pagoService, "asientoContableService", mock(AsientoContableService.class));
        ReflectionTestUtils.setField(pagoService, "tipoCambioService", new TipoCambioService(mock(TipoCambioRepository.class)));
        ReflectionTestUtils.setField(pagoService, "cuentaBancariaService", mock(CuentaBancariaService.class));
        ReflectionTestUtils.setField(pagoService, "notaFacturaPrecondiciones",
                new NotaFacturaPrecondiciones(mock(NotaFacturaRepository.class)));
        ReflectionTestUtils.setField(pagoService, "clock", clock);

        Pago conFechaPropia = new Pago();
        conFechaPropia.setCliente(cliente);
        conFechaPropia.setMonto(new BigDecimal("10000.00"));
        conFechaPropia.setMetodoPago(MetodoPago.EFECTIVO);
        conFechaPropia.setTipoPago(TipoPago.ADELANTO);
        conFechaPropia.setEstado(EstadoPago.PENDIENTE);
        conFechaPropia.setFechaPago(LocalDateTime.of(2026, 11, 15, 14, 30));

        Pago guardado1 = pagoService.registrarPago(conFechaPropia);
        assertThat(guardado1.getNumeroPago()).isEqualTo("PAG-20261115-0001");

        // Sin fecha explícita, usa LocalDateTime.now(clock) → 2026-12-31 en Costa Rica
        Pago sinFecha = new Pago();
        sinFecha.setCliente(cliente);
        sinFecha.setMonto(new BigDecimal("5000.00"));
        sinFecha.setMetodoPago(MetodoPago.EFECTIVO);
        sinFecha.setTipoPago(TipoPago.ADELANTO);
        sinFecha.setEstado(EstadoPago.PENDIENTE);

        Pago guardado2 = pagoService.registrarPago(sinFecha);
        assertThat(guardado2.getNumeroPago()).isEqualTo("PAG-20261231-0001");
    }
}
