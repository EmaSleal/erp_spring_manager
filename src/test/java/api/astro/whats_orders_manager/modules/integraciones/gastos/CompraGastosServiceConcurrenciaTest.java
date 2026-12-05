package api.astro.whats_orders_manager.modules.integraciones.gastos;

import api.astro.whats_orders_manager.modules.compras.dto.CompraContadoResultadoDTO;
import api.astro.whats_orders_manager.modules.compras.service.BorradorCompraService;
import api.astro.whats_orders_manager.modules.compras.service.CompraContadoService;
import api.astro.whats_orders_manager.modules.configuracion.dto.HaciendaConsultaDTO;
import api.astro.whats_orders_manager.modules.configuracion.service.HaciendaApiService;
import api.astro.whats_orders_manager.modules.contabilidad.enums.EstadoCuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaContable;
import api.astro.whats_orders_manager.modules.contabilidad.model.CuentaPorPagar;
import api.astro.whats_orders_manager.modules.contabilidad.periodo.service.ValidadorPeriodoAsiento;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaContableRepository;
import api.astro.whats_orders_manager.modules.contabilidad.repository.CuentaPorPagarRepository;
import api.astro.whats_orders_manager.modules.integraciones.gastos.contrato.SolicitudCompraGastos;
import api.astro.whats_orders_manager.modules.integraciones.gastos.model.CompraOrigenExterno;
import api.astro.whats_orders_manager.modules.integraciones.gastos.repository.CompraOrigenExternoRepository;
import api.astro.whats_orders_manager.modules.integraciones.gastos.service.CompraGastosService;
import api.astro.whats_orders_manager.modules.proveedores.model.Proveedor;
import api.astro.whats_orders_manager.modules.proveedores.repository.ProveedorRepository;
import api.astro.whats_orders_manager.modules.proveedores.service.ProveedorService;
import api.astro.whats_orders_manager.modules.seguridad.model.Usuario;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T-079 / P-159: pruebas unitarias determinísticas de las tres carreras de concurrencia en {@link CompraGastosService}:
 * (1) re-verificación de idempotencia antes de 409, (2) recuperación ante DataIntegrityViolation/CannotAcquireLock al crear
 * proveedor nuevo, y (3) reintento acotado ante bloqueos transitorios/deadlock en registro y borrador.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("P-159 — CompraGastosService: carreras de concurrencia determinísticas")
class CompraGastosServiceConcurrenciaTest {

    private static final String ORIGEN_ID = "msg-conc-1";
    private static final String CEDULA = "3101666666";
    private static final String CONSECUTIVO = "00100001010000000801";
    private static final String CLAVE = "506201126003101666666" + CONSECUTIVO + "100000001";
    private static final String RESPUESTA_GUARDADA =
        "{\"estado\":\"REGISTRADA\",\"cuenta_por_pagar\":\"CXP-0001\",\"id\":42,\"motivos\":[]}";

    @Mock private CompraOrigenExternoRepository origenRepository;
    @Mock private CompraContadoService compraContadoService;
    @Mock private BorradorCompraService borradorService;
    @Mock private ProveedorRepository proveedorRepository;
    @Mock private ProveedorService proveedorService;
    @Mock private HaciendaApiService haciendaApiService;
    @Mock private CuentaPorPagarRepository cuentaPorPagarRepository;
    @Mock private CuentaContableRepository cuentaContableRepository;
    @Mock private ValidadorPeriodoAsiento validadorPeriodo;
    @Mock private PlatformTransactionManager txManager;

    private CompraGastosService service;
    private Usuario tecnico;

    @BeforeEach
    void setUp() {
        lenient().when(txManager.getTransaction(any(TransactionDefinition.class)))
            .thenAnswer(inv -> new SimpleTransactionStatus());
        lenient().doNothing().when(txManager).commit(any(TransactionStatus.class));
        lenient().doNothing().when(txManager).rollback(any(TransactionStatus.class));
        Clock clock = Clock.fixed(Instant.parse("2026-11-20T18:00:00Z"), ZoneOffset.ofHours(-6));
        service = new CompraGastosService(origenRepository, compraContadoService, borradorService, proveedorRepository,
            proveedorService, haciendaApiService, cuentaPorPagarRepository, cuentaContableRepository, validadorPeriodo,
            new ObjectMapper(), clock, txManager);
        tecnico = new Usuario();
    }

    @Test
    @DisplayName("carrera 1a: duplicadoPorClave detectado tras otro hilo con el mismo origen_id → 200, no 409")
    void carreraDuplicadoPorClaveMismoOrigenDevuelve200() {
        SolicitudCompraGastos s = solicitudValida(ORIGEN_ID);
        CompraOrigenExterno guardado = CompraOrigenExterno.builder().respuesta(RESPUESTA_GUARDADA).build();
        CuentaPorPagar cxp = CuentaPorPagar.builder().id(42L).numero("CXP-0001").build();

        when(origenRepository.findByOrigenExternoAndOrigenExternoId(CompraGastosService.ORIGEN, ORIGEN_ID))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(guardado));
        when(cuentaPorPagarRepository.findFirstByClaveComprobanteAndEstadoNot(CLAVE, EstadoCuentaPorPagar.ANULADA))
            .thenReturn(Optional.of(cxp));

        CompraGastosService.Respuesta r = service.procesar(s, null, tecnico);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.cuerpo()).containsEntry("estado", "REGISTRADA").containsEntry("cuenta_por_pagar", "CXP-0001");
    }

    @Test
    @DisplayName("carrera 1b: duplicado por proveedor+consecutivo del mismo origen_id → 200, no 409")
    void carreraDuplicadoPorProveedorMismoOrigenDevuelve200() {
        SolicitudCompraGastos s = solicitudValida(ORIGEN_ID);
        Proveedor prov = Proveedor.builder().id(7L).cedula(CEDULA).nombre("Prov").build();
        CompraOrigenExterno guardado = CompraOrigenExterno.builder().respuesta(RESPUESTA_GUARDADA).build();
        CuentaPorPagar cxp = CuentaPorPagar.builder().id(42L).numero("CXP-0001").build();

        when(origenRepository.findByOrigenExternoAndOrigenExternoId(CompraGastosService.ORIGEN, ORIGEN_ID))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(guardado));
        when(cuentaPorPagarRepository.findFirstByClaveComprobanteAndEstadoNot(CLAVE, EstadoCuentaPorPagar.ANULADA))
            .thenReturn(Optional.empty());
        when(proveedorRepository.findByCedula(CEDULA)).thenReturn(Optional.of(prov));
        when(cuentaPorPagarRepository.findFirstByProveedorAndComprobanteNormalizado(prov, CONSECUTIVO))
            .thenReturn(Optional.of(cxp));

        CompraGastosService.Respuesta r = service.procesar(s, null, tecnico);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.cuerpo()).containsEntry("estado", "REGISTRADA").containsEntry("cuenta_por_pagar", "CXP-0001");
    }

    @Test
    @DisplayName("conflicto real: duplicadoPorClave con distinto origen_id (sin fila de idempotencia) → 409")
    void conflictoRealDistintoOrigenDevuelve409() {
        SolicitudCompraGastos s = solicitudValida("msg-otro-origen");
        CuentaPorPagar cxp = CuentaPorPagar.builder().id(42L).numero("CXP-0001").build();

        when(origenRepository.findByOrigenExternoAndOrigenExternoId(CompraGastosService.ORIGEN, "msg-otro-origen"))
            .thenReturn(Optional.empty());
        when(cuentaPorPagarRepository.findFirstByClaveComprobanteAndEstadoNot(CLAVE, EstadoCuentaPorPagar.ANULADA))
            .thenReturn(Optional.of(cxp));

        CompraGastosService.Respuesta r = service.procesar(s, null, tecnico);
        assertThat(r.status()).isEqualTo(409);
        assertThat(r.cuerpo()).containsEntry("cuenta_por_pagar", "CXP-0001");
    }

    @Test
    @DisplayName("carrera 2: DataIntegrityViolation al crear proveedor nuevo → relee el proveedor y registra, nunca BORRADOR")
    void carreraCrearProveedorDataIntegrityRegistra() {
        SolicitudCompraGastos s = solicitudValida(ORIGEN_ID);
        Proveedor prov = Proveedor.builder().id(9L).cedula(CEDULA).nombre("Proveedor Nuevo").build();
        CuentaContable cuenta = new CuentaContable();
        cuenta.setIdCuenta(5L);

        when(origenRepository.findByOrigenExternoAndOrigenExternoId(CompraGastosService.ORIGEN, ORIGEN_ID))
            .thenReturn(Optional.empty());
        when(cuentaPorPagarRepository.findFirstByClaveComprobanteAndEstadoNot(CLAVE, EstadoCuentaPorPagar.ANULADA))
            .thenReturn(Optional.empty());
        when(proveedorRepository.findByCedula(CEDULA))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(prov));
        when(haciendaApiService.consultarContribuyente(CEDULA)).thenReturn(
            HaciendaConsultaDTO.builder().exitosa(true).nombre("Proveedor Nuevo").build());
        when(proveedorService.crear(any())).thenThrow(new DataIntegrityViolationException("Duplicate entry for cedula"));
        when(cuentaPorPagarRepository.findFirstByProveedorAndComprobanteNormalizado(prov, CONSECUTIVO))
            .thenReturn(Optional.empty());
        when(validadorPeriodo.estaCerrado(s.fecha())).thenReturn(false);
        when(cuentaContableRepository.findByCodigo(CompraGastosService.CODIGO_CUENTA_COMPRA))
            .thenReturn(Optional.of(cuenta));
        when(origenRepository.saveAndFlush(any(CompraOrigenExterno.class))).thenAnswer(inv -> inv.getArgument(0));
        when(compraContadoService.registrar(any(), eq(null), eq(tecnico)))
            .thenReturn(new CompraContadoResultadoDTO(42L, "CXP-0001", 10L, "PAG-0001", List.of(), false));

        CompraGastosService.Respuesta r = service.procesar(s, null, tecnico);
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.cuerpo()).containsEntry("estado", "REGISTRADA").containsEntry("cuenta_por_pagar", "CXP-0001");
        verify(borradorService, never()).crear(any(), any());
    }

    @Test
    @DisplayName("carrera 3: deadlock (CannotAcquireLockException) en registrar → reintenta y devuelve 200 al confirmar el ganador")
    void carreraDeadlockEnRegistrarReintentaYDevuelve200() {
        SolicitudCompraGastos s = solicitudValida(ORIGEN_ID);
        Proveedor prov = Proveedor.builder().id(9L).cedula(CEDULA).nombre("Proveedor").build();
        CuentaContable cuenta = new CuentaContable();
        cuenta.setIdCuenta(5L);
        CompraOrigenExterno guardado = CompraOrigenExterno.builder().respuesta(RESPUESTA_GUARDADA).build();

        when(origenRepository.findByOrigenExternoAndOrigenExternoId(CompraGastosService.ORIGEN, ORIGEN_ID))
            .thenReturn(Optional.empty()) // pre-check inicial
            .thenReturn(Optional.empty()) // tras deadlock intento 1 (ganador aún no confirma)
            .thenReturn(Optional.of(guardado)); // al inicio del intento 2 (ganador confirmó)
        when(cuentaPorPagarRepository.findFirstByClaveComprobanteAndEstadoNot(CLAVE, EstadoCuentaPorPagar.ANULADA))
            .thenReturn(Optional.empty());
        when(proveedorRepository.findByCedula(CEDULA)).thenReturn(Optional.of(prov));
        when(cuentaPorPagarRepository.findFirstByProveedorAndComprobanteNormalizado(prov, CONSECUTIVO))
            .thenReturn(Optional.empty());
        when(validadorPeriodo.estaCerrado(s.fecha())).thenReturn(false);
        when(cuentaContableRepository.findByCodigo(CompraGastosService.CODIGO_CUENTA_COMPRA))
            .thenReturn(Optional.of(cuenta));
        when(origenRepository.saveAndFlush(any(CompraOrigenExterno.class)))
            .thenThrow(new CannotAcquireLockException("Deadlock found when trying to get lock"));

        CompraGastosService.Respuesta r = service.procesar(s, null, tecnico);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.cuerpo()).containsEntry("estado", "REGISTRADA").containsEntry("cuenta_por_pagar", "CXP-0001");
        verify(origenRepository, times(1)).saveAndFlush(any(CompraOrigenExterno.class));
        verify(borradorService, never()).crear(any(), any());
    }

    private static SolicitudCompraGastos solicitudValida(String origenId) {
        return new SolicitudCompraGastos(
            1,
            origenId,
            OffsetDateTime.parse("2026-11-20T12:00:00-06:00"),
            CLAVE,
            CONSECUTIVO,
            LocalDate.of(2026, 11, 20),
            "CRC",
            CEDULA,
            "Proveedor Prueba",
            new BigDecimal("10000.00"),
            BigDecimal.ZERO,
            new BigDecimal("1300.00"),
            new BigDecimal("11300.00"),
            List.of(new SolicitudCompraGastos.Linea("Mercadería", "08",
                new BigDecimal("10000.00"), new BigDecimal("1300.00"), new BigDecimal("11300.00"))),
            "{}"
        );
    }
}
